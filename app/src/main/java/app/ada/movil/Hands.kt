package app.ada.movil

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import app.ada.movil.core.Screens
import app.ada.movil.core.UiItem

/**
 * Las manos de ADA: con el permiso de Accesibilidad puede leer la pantalla y tocar.
 * No guarda ni mira nada por su cuenta: solo actúa cuando hay un pedido en curso.
 */
class Hands : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(i: Intent?): Boolean { instance = null; return super.onUnbind(i) }
    override fun onDestroy() { instance = null; super.onDestroy() }
    override fun onAccessibilityEvent(e: AccessibilityEvent?) {}
    override fun onInterrupt() {}

    class View(val pkg: String, val items: List<UiItem>, val nodes: List<AccessibilityNodeInfo>)

    /** Lo que se ve de la app que está adelante, sin contar el reborde de ADA ni el teclado. */
    fun look(): View? {
        val apps = runCatching { windows }.getOrNull().orEmpty().filter { it.type == AccessibilityWindowInfo.TYPE_APPLICATION }
        val roots = apps.sortedByDescending { (if (it.isFocused) 2 else 0) + if (it.isActive) 1 else 0 }.mapNotNull { it.root }
        val root = roots.firstOrNull { it.packageName != packageName } ?: rootInActiveWindow ?: return null
        val items = ArrayList<UiItem>(); val nodes = ArrayList<AccessibilityNodeInfo>()
        walk(root, items, nodes, 0)
        return View(root.packageName?.toString().orEmpty(), items, nodes)
    }

    private fun walk(n: AccessibilityNodeInfo, items: MutableList<UiItem>, nodes: MutableList<AccessibilityNodeInfo>, depth: Int) {
        if (depth > 60 || items.size > 400 || !n.isVisibleToUser) return
        val r = Rect().also { n.getBoundsInScreen(it) }
        val hint = Build.VERSION.SDK_INT >= 26 && n.isShowingHintText
        val own = (n.contentDescription ?: n.text)?.toString().orEmpty()
        // Un botón suele tener el nombre en un hijo: se junta acá y no se repite.
        val inside = if (n.isClickable && !n.isEditable && own.isBlank()) texts(n, 0).joinToString(" ").take(160) else ""
        val label = if (n.isEditable) n.text?.toString().orEmpty().ifBlank { n.hintText?.toString().orEmpty() } else own.ifBlank { inside }
        if (label.isNotBlank() || n.isClickable || n.isEditable) {
            items += UiItem(if (n.isPassword) "" else label, n.viewIdResourceName.orEmpty(), n.isEditable, n.isClickable, n.isPassword, r.left, r.top, r.right, r.bottom, hint || n.isEditable && n.text.isNullOrBlank(), n.isEnabled)
            nodes += n
        }
        for (i in 0 until n.childCount) { val c = n.getChild(i) ?: continue
            if (inside.isNotEmpty() && !c.isClickable && !c.isEditable && c.childCount == 0) continue
            walk(c, items, nodes, depth + 1) }
    }
    private fun texts(n: AccessibilityNodeInfo, depth: Int): List<String> = if (depth > 5) emptyList() else (0 until n.childCount).flatMap { i ->
        val c = n.getChild(i); if (c == null || c.isClickable || c.isPassword) emptyList() else listOfNotNull((c.contentDescription ?: c.text)?.toString()?.takeIf { it.isNotBlank() }) + texts(c, depth + 1) }

    fun tap(n: AccessibilityNodeInfo): Boolean {
        var t: AccessibilityNodeInfo? = n; var up = 0
        while (t != null && !t.isClickable && up++ < 4) t = t.parent
        if (t?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) return true
        val r = Rect().also { n.getBoundsInScreen(it) }; if (r.isEmpty) return false
        val p = Path().apply { moveTo(r.exactCenterX(), r.exactCenterY()) }
        AdaService.instance?.run { bubble.aside(); island.aside() }
        return dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 60)).build(), null, null)
    }

    fun write(n: AccessibilityNodeInfo, text: String): Boolean {
        n.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
        return n.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) })
    }

    fun swipe(down: Boolean): Boolean {
        val m = resources.displayMetrics; val x = m.widthPixels / 2f; val a = m.heightPixels * 0.72f; val b = m.heightPixels * 0.3f
        val p = Path().apply { if (down) { moveTo(x, a); lineTo(x, b) } else { moveTo(x, b); lineTo(x, a) } }
        AdaService.instance?.run { bubble.aside(); island.aside() }
        return dispatchGesture(GestureDescription.Builder().addStroke(GestureDescription.StrokeDescription(p, 0, 280)).build(), null, null)
    }

    /**
     * Con la app [pkg] ya abriéndose: pone [text] donde se escribe, toca enviar y comprueba que el campo quedó vacío.
     * Devuelve null si salió, o el motivo si no.
     */
    fun send(pkg: String, text: String, stop: () -> Boolean): String? {
        val end = System.currentTimeMillis() + 12_000; var written = 0L; var tapped = 0
        while (System.currentTimeMillis() < end) {
            if (stop()) return "se canceló"
            Thread.sleep(if (tapped > 0) 250 else 120)
            val v = look() ?: continue
            if (v.pkg != pkg) continue
            val at = Screens.input(v.items)
            if (at == null) { if (tapped > 0) return null; continue }
            val field = v.items[at]; val has = if (field.hint) "" else field.label
            val mine = Screens.plain(has).let { h -> h.isNotEmpty() && Screens.plain(text).let { t -> h.contains(t.take(60)) } }
            if (tapped > 0) { if (!mine) return null; if (tapped >= 3) return "no se pudo tocar enviar" }
            if (!mine) {
                if (has.isNotBlank()) return "había un borrador sin mandar y no lo quise pisar"
                if (written != 0L && System.currentTimeMillis() - written < 1200) continue
                written = System.currentTimeMillis(); write(v.nodes[at], text); continue
            }
            val b = Screens.send(v.items, field)
            val ok = if (b != null) tap(v.nodes[b]) else Build.VERSION.SDK_INT >= 30 && System.currentTimeMillis() - written > 1500 && v.nodes[at].performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id)
            if (ok) { tapped++; Thread.sleep(500) }
        }
        return if (tapped > 0) "no pude comprobar que haya salido" else "no encontré dónde escribir o el botón de enviar"
    }

    companion object {
        @Volatile var instance: Hands? = null; private set
        /** Esta versión de la app trae el permiso de manejar otras apps. */
        fun included(c: Context) = runCatching { c.packageManager.getServiceInfo(ComponentName(c, Hands::class.java), 0) }.isSuccess
        fun enabled(c: Context): Boolean = instance != null || Settings.Secure.getString(c.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            .split(':').any { ComponentName.unflattenFromString(it) == ComponentName(c, Hands::class.java) }
    }
}
