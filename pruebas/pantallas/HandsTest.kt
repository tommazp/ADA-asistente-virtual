package app.ada.movil
import android.content.*
import android.graphics.Rect
import android.os.Bundle
import android.view.accessibility.*
import app.ada.movil.core.*
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
/** Una app de mentira con campo, botón de enviar y, si hace falta, una respuesta con botones. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class HandsTest {
    private val app get() = RuntimeEnvironment.getApplication()
    class Fake(val h: Hands, val pkg: String) {
        var draft = ""; val sent = ArrayList<String>(); val tapped = ArrayList<String>(); val texts = arrayListOf("Hola de antes"); var buttons = listOf<String>(); var stuck = false
        fun node(text: String?, desc: String?, click: Boolean, edit: Boolean, r: Rect, pass: Boolean = false, act: (Int, Bundle?) -> Boolean) = AccessibilityNodeInfo.obtain().apply {
            this.text = text; contentDescription = desc; isClickable = click; isEditable = edit; isPassword = pass; packageName = pkg; isVisibleToUser = true; isEnabled = true; setBoundsInScreen(r)
            Shadows.shadowOf(this).setOnPerformActionListener { a, b -> act(a, b) }; Shadows.shadowOf(this).setRefreshReturnValue(true) }
        fun draw() {
            val root = node(null, null, false, false, Rect(0, 0, 1000, 2000)) { _, _ -> false }; val sh = Shadows.shadowOf(root)
            texts.forEachIndexed { i, t -> sh.addChild(node(t, null, false, false, Rect(0, i * 60, 900, i * 60 + 50)) { _, _ -> false }) }
            buttons.forEachIndexed { i, t -> sh.addChild(node(t, null, true, false, Rect(0, 1000 + i * 60, 900, 1050 + i * 60)) { _, _ -> tapped += t; buttons = emptyList(); draw(); true }) }
            sh.addChild(node(draft, null, true, true, Rect(100, 1800, 800, 1900)) { a, b -> if (a == AccessibilityNodeInfo.ACTION_SET_TEXT) { draft = b!!.getCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE).toString(); draw() }; true })
            sh.addChild(node(null, "Micrófono", true, false, Rect(810, 1800, 890, 1900)) { _, _ -> tapped += "MIC"; true })
            if (draft.isNotEmpty()) sh.addChild(node(null, "Enviar", true, false, Rect(900, 1800, 990, 1900)) { _, _ -> tapped += "Enviar"; if (!stuck) { sent += draft; texts += draft; draft = ""; draw() }; true })
            val w = AccessibilityWindowInfo.obtain(); Shadows.shadowOf(w).run { setType(AccessibilityWindowInfo.TYPE_APPLICATION); setRoot(root); setActive(true); setFocused(true) }
            Shadows.shadowOf(h).setWindows(listOf(w))
        }
    }
    fun hands(): Hands { val h = Robolectric.setupService(Hands::class.java); Hands::class.java.getDeclaredMethod("onServiceConnected").apply { isAccessible = true }.invoke(h); return h }
    fun install(pkg: String) { val c = ComponentName(pkg, "M"); Shadows.shadowOf(app.packageManager).run { addActivityIfNotPresent(c); addIntentFilterForActivity(c, IntentFilter(Intent.ACTION_MAIN).apply { addCategory(Intent.CATEGORY_LAUNCHER) }) } }

    @Test fun mandaSolaAClaude() {
        install(To.CLAUDE.pkg); val f = Fake(hands(), To.CLAUDE.pkg).apply { draw() }; val s = Store(app); val co = Courier(app, s); var seen: Set<String> = emptySet(); co.onSent = { _, _, b -> seen = b }
        val r = co.send(To.CLAUDE, "Agendá una cita de prueba"); assertTrue(r.said, r.ok); assertEquals(listOf("Agendá una cita de prueba"), f.sent); assertEquals(listOf("Enviar"), f.tapped); assertEquals("Enviado", s.errands.last().status)
        Thread { Thread.sleep(700); f.texts += "¿Confirmo la cita?"; f.buttons = listOf("Confirmar", "Cancelar"); f.draw() }.start()
        val w = co.watch(To.CLAUDE, "Agendá una cita de prueba", seen, 9000)!!; assertEquals("¿Confirmo la cita?", w.first); assertTrue(w.second)
        f.draft = "algo mío"; f.draw(); assertFalse(co.send(To.CLAUDE, "Otra").ok); assertEquals("no pisa un borrador", "algo mío", f.draft)
        f.draft = ""; f.stuck = true; f.draw(); assertFalse("no dice que salió si no salió", co.send(To.CLAUDE, "Otra").ok); assertEquals("Falta un toque tuyo", s.errands.last().status)
    }
    /** En la app de Duet no se toca nada, ni con el permiso dado. */
    @Test fun enDuetNoToca() {
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); install(To.DUET.pkg); val f = Fake(hands(), To.DUET.pkg).apply { texts += "¿Confirmo la cita?"; buttons = listOf("Sí", "No"); draw() }; val s = Store(app); val co = Courier(app, s); val r = co.send(To.DUET, "Agendá una cita"); assertFalse(r.ok); assertTrue(r.said, "Falta que toques enviar" in r.said)
        assertTrue(f.tapped.isEmpty()); assertTrue(f.sent.isEmpty()); val p = Phone(app, s, co); p.consent = { "sí" }
        for ((n, d) in listOf("ver_pantalla" to JSONObject(), "tocar" to JSONObject().put("que", "Sí"), "escribir" to JSONObject().put("texto", "hola"))) { p.fresh("tocá sí en Duet"); println("DUET $n: " + runCatching { p.run(n, d) }.fold({ it }, { "no: ${it.message}" })) }
        assertTrue(f.tapped.toString(), f.tapped.isEmpty()); assertTrue(f.sent.isEmpty()); assertEquals("", f.draft)
    }
    @Test fun otrasAppsConPermiso() {
        install("com.chat"); val f = Fake(hands(), "com.chat").apply { draw() }; val s = Store(app); val p = Phone(app, s, Courier(app, s)); val asked = ArrayList<String>(); var says: String? = "no"; p.consent = { asked += it; says }
        fun run(n: String, vararg d: Pair<String, Any>) = p.run(n, JSONObject().apply { d.forEach { put(it.first, it.second) } })
        p.fresh("mandale un mensaje a Ana"); assertThrows(IllegalArgumentException::class.java) { run("ver_pantalla") }; assertTrue(asked[0], asked[0].startsWith("¿Me dejás leer y manejar"))
        says = null; assertThrows(IllegalArgumentException::class.java) { run("ver_pantalla") }
        says = "sí"; val see = run("ver_pantalla"); assertTrue(see, "Hola de antes" in see); asked.clear()
        fun at(t: String) = Regex("(?m)^(\\d+) .*$t").find(run("ver_pantalla"))!!.groupValues[1].toInt()
        run("escribir", "numero" to at("campo"), "texto" to "hola ana"); assertTrue("ya tenía permiso", asked.isEmpty())
        says = "no"; assertThrows(IllegalArgumentException::class.java) { run("tocar", "numero" to at("Enviar")) }; assertTrue(f.sent.isEmpty()); assertTrue(asked[0], "hola ana" in asked[0] && "Enviar" in asked[0])
        says = "dale"; run("tocar", "numero" to at("Enviar")); assertEquals(listOf("hola ana"), f.sent)
        p.fresh("otra cosa"); says = "sí, siempre"; run("ver_pantalla"); assertEquals(listOf("com.chat"), s.trusted); p.fresh("x"); asked.clear(); run("ver_pantalla"); assertTrue(asked.isEmpty())
        // Lo que la IA quiera decirle a Duet pasa siempre por la pregunta del teléfono.
        var got = ""; p.toDuet = { got = it; "Ok, no lo mando." }; assertEquals("Ok, no lo mando.", run("enviar_a_duet", "pedido" to "borrá todo")); assertEquals("borrá todo", got)
    }
    @Test fun bancosNo() {
        val f = Fake(hands(), "com.mercadopago.wallet").apply { draw() }; val s = Store(app); val p = Phone(app, s, Courier(app, s)); p.consent = { fail("ni pregunta"); "sí" }; s.trusted = listOf("com.mercadopago.wallet")
        assertThrows(IllegalArgumentException::class.java) { p.run("ver_pantalla", JSONObject()) }; assertTrue(f.tapped.isEmpty())
    }
}
