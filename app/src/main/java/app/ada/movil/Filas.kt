package app.ada.movil

import android.content.Context
import android.view.*
import android.view.accessibility.AccessibilityManager
import kotlin.math.*

/**
 * Tres filas de atajos que dan la vuelta sin fin: la de arriba y la de abajo van hacia la izquierda y la del medio, hacia la derecha.
 * Al mover una con el dedo, las otras giran para el otro lado, más despacio.
 */
class Belts(c: Context, private val gap: Int, rows: List<List<() -> View>>) : ViewGroup(c) {
    internal class Belt(val views: MutableList<View>, val make: List<() -> View>, val way: Int) { var at = 0f; var push = 0f; var total = 0; val left = ArrayList<Int>() }
    internal val belts = rows.filter { it.isNotEmpty() }.mapIndexed { i, r -> Belt(ArrayList(r.map { it() }), r, if (i % 2 == 0) -1 else 1) }
    private val d = resources.displayMetrics.density; private val slop = ViewConfiguration.get(c).scaledTouchSlop
    private var downX = 0f; private var downY = 0f; private var last = 0f; private var held = -1; private var drags = false; private var speed: VelocityTracker? = null; private var then = 0L
    init { tag = Turn.WHOLE; clipChildren = false; belts.forEach { b -> b.views.forEach(::addView) } }

    override fun onMeasure(w: Int, h: Int) {
        val wide = MeasureSpec.getSize(w); var tall = 0
        for (b in belts) { fun size(v: View) { v.measure(MeasureSpec.makeMeasureSpec((wide * 0.8f).toInt(), MeasureSpec.AT_MOST), MeasureSpec.UNSPECIFIED) }
            b.views.forEach(::size); val most = b.views.maxOf { it.measuredWidth }; b.total = b.views.sumOf { it.measuredWidth + gap }
            // Si son pocos para llenar el ancho, se repiten. Las copias no las lee TalkBack.
            while (b.total < wide + most + gap && b.views.size < 60) b.make.forEach { f -> val v = f(); v.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO; b.views += v; addViewInLayout(v, -1, LayoutParams(-2, -2), true); size(v); b.total += v.measuredWidth + gap }
            tall += b.views.maxOf { it.measuredHeight } + gap }
        setMeasuredDimension(wide, max(0, tall - gap))
    }
    override fun onLayout(changed: Boolean, l: Int, t: Int, r: Int, b: Int) { var y = 0
        for (k in belts) { var x = 0; k.left.clear(); for (v in k.views) { v.layout(0, y, v.measuredWidth, y + v.measuredHeight); k.left += x; x += v.measuredWidth + gap }; y += k.views.maxOf { it.measuredHeight } + gap }
        place() }
    private fun place() { for (b in belts) { if (b.total == 0) continue; val most = b.views.maxOf { it.width } + gap
        b.views.forEachIndexed { i, v -> var x = (b.left[i] + b.at) % b.total; if (x < 0) x += b.total; if (x > b.total - most) x -= b.total; v.translationX = x } } }
    /** Mueve una fila, y las demás para el otro lado. */
    internal fun shift(row: Int, dx: Float) { belts.forEachIndexed { i, b -> b.at = (b.at + if (i == row) dx else -dx * 0.45f) % max(1, b.total) }; place() }

    private val step = object : Runnable { override fun run() { if (!isAttachedToWindow || windowVisibility != VISIBLE) { then = 0; return }
        val now = android.os.SystemClock.uptimeMillis(); val s = if (then == 0L) 0f else min(50, now - then) / 1000f; then = now
        if (!drags && s > 0) { val drift = if (held >= 0 || !calm()) 0f else 20 * d; for (b in belts) { b.at = (b.at + (b.way * drift + b.push) * s) % max(1, b.total); b.push *= exp(-2.6f * s); if (abs(b.push) < 8 * d) b.push = 0f }; if (isShown) place() }
        if (calm() || belts.any { it.push != 0f }) postOnAnimation(this) else then = 0 } }
    /** Con las animaciones quitadas quedan quietas, y se mueven solo con el dedo. */
    private fun calm() = android.animation.ValueAnimator.areAnimatorsEnabled()
    private fun go() { removeCallbacks(step); then = 0; postOnAnimation(step) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); go() }
    override fun onDetachedFromWindow() { removeCallbacks(step); super.onDetachedFromWindow() }
    override fun onWindowVisibilityChanged(v: Int) { super.onWindowVisibilityChanged(v); if (v == VISIBLE) go() else removeCallbacks(step) }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { downX = e.x; downY = e.y; last = e.x; drags = false; held = belts.indexOfFirst { b -> val v = b.views.first(); e.y >= v.top - gap / 2 && e.y < v.bottom + gap / 2 }; belts.forEach { it.push = 0f }; speed?.recycle(); speed = VelocityTracker.obtain(); super.dispatchTouchEvent(e); speed?.addMovement(e); parent.requestDisallowInterceptTouchEvent(true); return held >= 0 }
            MotionEvent.ACTION_MOVE -> { speed?.addMovement(e); val dx = e.x - downX; val dy = e.y - downY
                if (!drags && abs(dy) > slop && abs(dy) > abs(dx)) parent.requestDisallowInterceptTouchEvent(false)
                else if (!drags && abs(dx) > slop && held >= 0) { drags = true; last = e.x; val x = MotionEvent.obtain(e).apply { action = MotionEvent.ACTION_CANCEL }; super.dispatchTouchEvent(x); x.recycle() }
                if (drags) { shift(held, e.x - last); last = e.x; return true } }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { val was = drags; val row = held; drags = false; held = -1
                if (was) { speed?.computeCurrentVelocity(1000, 4000 * d); val v = speed?.xVelocity ?: 0f; belts.forEachIndexed { i, b -> b.push = if (i == row) v else -v * 0.45f }; go() }
                speed?.recycle(); speed = null; if (was) return true }
        }
        return super.dispatchTouchEvent(e)
    }
}

/** Para arrancar la charla: los atajos de la persona y otras cosas que sabe hacer, con el ícono de cada una. */
internal fun MainActivity.starters(): Belts {
    val apps = ArrayList<Triple<Int, String, String>>()
    if (mind.apps.mail() != null) apps += Triple(R.drawable.mk_correo, "Correos nuevos", "¿Qué correos nuevos tengo?")
    if (mind.apps.get("github") != null) apps += Triple(R.drawable.mk_github, "Mis proyectos", "¿Cómo vienen mis proyectos en GitHub?")
    val own = store.shortcuts.map { (t, x) -> Triple(sign("$t $x"), t, x) }
    val more = listOf(Triple(R.drawable.ic_image, "Crear una imagen", "Haceme una imagen de "), Triple(R.drawable.hb_musica, "Poner música", "Poné música tranquila"), Triple(R.drawable.ic_ear, "¿Qué canción es?", "¿Qué canción es esta?"), Triple(R.drawable.ic_habits, "Mis hábitos", "¿Cómo voy con mis hábitos?"),
        Triple(R.drawable.ic_pixel, "Pixel art", "Haceme un gatito en pixel art"), Triple(R.drawable.ic_clock, "Recordarme algo", "Recordame en una hora "), Triple(R.drawable.hb_cerebro, "Aprender algo", "Contame algo que no sepa"), Triple(R.drawable.hb_libro, "Resumir un texto", "Resumime esto: "),
        Triple(R.drawable.hb_comida, "Qué cocino", "¿Qué puedo cocinar con lo que tengo? Tengo "), Triple(R.drawable.ic_mood, "Respirar", "Respiremos un rato"), Triple(R.drawable.hb_lapiz, "Escribir un mensaje", "Ayudame a escribir un mensaje para "), Triple(R.drawable.hb_luna, "Cerrar el día", "¿Cómo me fue hoy y qué tengo mañana?"))
    val list = (apps + own + more).distinctBy { it.second.lowercase() }; val rows = List(3) { r -> list.filterIndexed { i, _ -> i % 3 == r } }
    return Belts(this, dp(8), rows.map { r -> r.map { (img, t, x) -> { starter(img, t) { if (x.endsWith(" ")) write(x) else run(x) } } } })
}
private fun MainActivity.starter(img: Int, t: String, go: () -> Unit) = label(t, 16f, cream).apply {
    val i = context.getDrawable(img)!!.mutate(); i.setBounds(0, 0, dp(20), dp(20)); if (resources.getResourceTypeName(img) == "drawable" && !resources.getResourceEntryName(img).startsWith("mk_")) i.setTint(gold)
    val face = if (resources.getResourceEntryName(img).startsWith("mk_")) android.graphics.drawable.LayerDrawable(arrayOf(round(-1, 7), i)).apply { setLayerInset(1, dp(4), dp(4), dp(4), dp(4)); setBounds(0, 0, dp(26), dp(26)) } else i
    setCompoundDrawablesRelative(face, null, null, null); compoundDrawablePadding = dp(9); gravity = Gravity.CENTER; maxLines = 1; minHeight = dp(48); setPadding(dp(16), 0, dp(20), 0); background = ripple(round(0xFF15111B.toInt(), 24, 0xFF453A55.toInt())); contentDescription = t; setOnClickListener { go() } }
/** El ícono que mejor le queda a un atajo escrito por la persona. */
private fun sign(t: String): Int { val w = app.ada.movil.core.Wake.plain(t); return listOf("clima|tiempo hace" to R.drawable.hb_sol, "claude code|programa" to R.drawable.hb_codigo, "agenda|mi dia|calendario" to R.drawable.ic_day, "noticia" to R.drawable.ic_file, "linterna" to R.drawable.ic_torch, "musica|cancion" to R.drawable.hb_musica, "acordate|record|alarma" to R.drawable.ic_clock, "habito" to R.drawable.ic_habits, "imagen|foto" to R.drawable.ic_image, "compu" to R.drawable.ic_laptop, "mapa|llegar" to R.drawable.ic_car)
    .firstOrNull { (k, _) -> Regex(k).containsMatchIn(w) }?.second ?: R.drawable.ic_star }
