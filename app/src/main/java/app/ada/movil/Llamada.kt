package app.ada.movil

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.*
import android.os.SystemClock
import android.text.SpannableString
import android.text.style.ForegroundColorSpan
import android.view.*
import android.view.animation.PathInterpolator
import android.widget.*
import app.ada.movil.core.*
import kotlin.math.max
import kotlin.math.min

/** Dibuja el anillo de puntitos: [r] es el radio, en píxeles, y [seen] cuánto se ve. */
class DotRing {
    private val dots = Dots(); private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }; private val pts = FloatArray(dots.x.size * 2)
    fun draw(k: Canvas, cx: Float, cy: Float, r: Float, t: Float, level: Float, seen: Float, /** Silenciado se apaga. */ gray: Float = 0f) {
        if (seen <= 0.01f) return
        dots.step(t, level, seen); val tint = Tint.now; val cell = r * dots.cell
        // De a grupos del mismo brillo: son unas diez pasadas y no mil.
        for (b in 1..STEPS) { var n = 0; for (i in dots.v.indices) if ((dots.v[i] * STEPS + 0.5f).toInt().coerceAtMost(STEPS) == b) { pts[n++] = cx + dots.x[i] * r; pts[n++] = cy + dots.y[i] * r }
            if (n == 0) continue; val v = b / STEPS.toFloat(); p.strokeWidth = cell * (0.22f + 0.6f * v); p.color = Tint.alpha(Tint.mix(tint.main, tint.glow, v).let { if (gray > 0) Tint.mix(it, 0xFF8E8A97.toInt(), gray) else it }, (255 * min(1f, 0.18f + 0.9f * v) * seen).toInt()); k.drawPoints(pts, 0, n, p) }
    }
    private companion object { const val STEPS = 10 }
}

/** Las palabras van apareciendo de a una, de apagadas a claras. */
@SuppressLint("ViewConstructor")
class Words(c: Context, private val color: Int) : TextView(c) {
    private var words = emptyList<String>(); private var born = LongArray(0); private val turn = Runnable { paint() }
    fun say(t: String) { val w = t.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }; if (w == words) return
        val same = words.zip(w).takeWhile { it.first == it.second }.size; val now = SystemClock.uptimeMillis(); born = LongArray(w.size) { if (it < same) born[it] else now + 55L * (it - same) }; words = w; paint() }
    private fun paint() { removeCallbacks(turn); val still = !ValueAnimator.areAnimatorsEnabled(); val now = SystemClock.uptimeMillis(); val s = SpannableString(words.joinToString(" ")); var at = 0; var more = false
        words.forEachIndexed { i, w -> val a = if (still) 1f else ((now - born[i]) / 380f).coerceIn(0f, 1f); if (a < 1f) { more = true; s.setSpan(ForegroundColorSpan(Tint.alpha(color, (255 * a).toInt())), at, at + w.length, 0) }; at += w.length + 1 }
        text = s; if (more) postDelayed(turn, 40) }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); removeCallbacks(turn) }
}

/**
 * La llamada adentro de la charla. El cuadro del mensaje se achica hasta ser el botón del teclado, el micrófono va al centro y al otro costado aparece el de terminar.
 * El anillo está en el medio, con lo que se va diciendo; si se lo baja, queda chiquito sobre el micrófono y se ve la charla.
 */
@SuppressLint("ViewConstructor")
class Call(private val a: MainActivity, private val under: View, private val dock: View, private val box: View, private val main: View, private val write: () -> Unit) : FrameLayout(a) {
    private val ring = DotRing(); private val loud = Loudness(); private var level = 0f
    private val words = Words(a, a.cream).apply { textSize = 23f; typeface = Face.plain; setTextColor(a.cream); gravity = Gravity.CENTER; setLineSpacing(0f, 1.16f); maxLines = 6 }
    private val talk = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; addView(words, LinearLayout.LayoutParams(-1, -2)) }
    private val line = a.label("", 15f, a.soft).apply { gravity = Gravity.CENTER; accessibilityLiveRegion = ACCESSIBILITY_LIVE_REGION_POLITE }
    private fun key(img: Int, about: String, go: () -> Unit) = a.icon(img, about, go).apply { background = a.ripple(a.oval(SHELL)) }
    private val keys = key(R.drawable.ic_keyboard, "Escribir") { aside = true; show(State.now, ""); write() }
    private val mic = a.icon(R.drawable.ic_mic, Halo.SHUSH) { AdaService.instance?.pause(!State.now.muted) }.apply { imageTintList = ColorStateList.valueOf(-1); background = a.ripple(a.oval(Tint.now.solid)) }
    private val end = key(R.drawable.ic_close, "Terminar la llamada") { AdaService.instance?.interrupt() }
    private val ink = Paint(Paint.ANTI_ALIAS_FLAG); private val shell = RectF()
    private fun down(on: Boolean) { State.update { copy(low = on) } }

    /** Eligió escribir: la llamada sigue, pero con el cuadro de siempre. */
    private var aside = false
    private var on = false; private var sunk = false; private var gray = 0f
    /** [form]: cuánto cambió de forma la barra. [stage]: cuánto se ve el anillo. */
    var form = 0f; private set
    var stage = 0f; private set
    /** Dónde está el anillo: 0, en el medio; 1, sobre el micrófono, con la charla a la vista. */
    var pos = 0f; private set
    private var forming: ValueAnimator? = null; private var staging: ValueAnimator? = null; private var sinking: ValueAnimator? = null
    /** Se lo está bajando: la charla necesita este lugar libre al final. */
    val room get() = if (on) a.dp(150) else 0; var onRoom: () -> Unit = {}

    init {
        visibility = GONE; setWillNotDraw(false); clipChildren = false
        addView(talk, LayoutParams(-1, -2, Gravity.TOP)); addView(line, LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(a.dp(24), 0, a.dp(24), a.dp(118)) })
        for (b in listOf(keys, mic, end)) addView(b, if (b === mic) LayoutParams(a.dp(60), a.dp(60), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = a.dp(38) } else LayoutParams(a.dp(48), a.dp(48), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = a.dp(44); val far = minOf((resources.displayMetrics.widthPixels * 0.31f).toInt(), a.dp(150)); leftMargin = if (b === keys) -far else far })
        contentDescription = null
    }

    private fun swell() = min(width * 0.34f, height * 0.19f)
    private fun ringY() = height * 0.35f + way() * pos
    private fun ringR() = swell() + (a.dp(30) - swell()) * pos
    private fun way() = (mic.top + mic.height / 2f - a.dp(104) - height * 0.35f).coerceAtLeast(1f)
    /** El gesto: subir y bajar el anillo, y tocarlo para interrumpirla. */
    private val pull = Pull(a, { pos }, { way() }, { sinking?.cancel(); pos = it; place() }, { low -> if (low != State.now.low) down(low) else sink(low) }) { val s = State.now; if (s.phase == Phase.LISTENING) down(!s.low) else a.talk() }
    private var mine = false
    @SuppressLint("ClickableViewAccessibility") override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) { mine = stage > 0.5f && kotlin.math.hypot(e.x - width / 2f, e.y - ringY()) < ringR() + a.dp(10); if (!mine) return stage > 0.5f && pos < 0.5f }
        return if (mine) pull.touch(e) else true }

    /** [note] es lo que está haciendo, si hay algo que contar. */
    fun show(s: State, note: String) {
        val live = s.aloud && (s.phase == Phase.LISTENING || s.phase == Phase.THINKING || s.phase == Phase.SPEAKING); if (!live) aside = false
        val want = live && !aside; val said = s.hearing.text.trim()
        if (want) {
            val hears = s.phase == Phase.LISTENING; val t = if (hears) said else if (s.phase == Phase.SPEAKING) s.saying.ifBlank { Live.tail(s.partial) } else s.said
            words.say(Signs.show(if (t.length > 230) "…" + t.takeLast(230).substringAfter(' ') else t)); words.alpha = if (s.phase == Phase.THINKING) 0.6f else 1f
            // Solo lo que no se ve solo: un problema, o algo puntual que esté haciendo.
            line.text = if (s.problem != null || s.phase == Phase.THINKING && note != "Pensando…") note else ""
            line.setTextColor(if (s.problem != null) a.bad else a.soft)
            Halo.dress(s, mic)
        }
        val calm = !ValueAnimator.areAnimatorsEnabled() || !isLaidOut || !MainActivity.visible
        if (want != on) { on = want; if (on && form == 0f) { pos = if (s.low) 1f else 0f; sunk = s.low }; onRoom(); forming = move(forming, form, if (on) 1f else 0f, if (calm) 0 else if (on) 460 else 340) { form = it; place() }
            staging = move(staging, stage, if (on) 1f else 0f, if (calm) 0 else if (on) 620 else 260, if (on && form < 1f) 180 else 0) { stage = it; place() } }
        if (want && s.low != sunk) sink(s.low, calm)
    }
    private fun sink(low: Boolean, calm: Boolean = !ValueAnimator.areAnimatorsEnabled()) { sunk = low; sinking = move(sinking, pos, if (low) 1f else 0f, if (calm) 0 else 420) { pos = it; place() } }

    private fun move(old: ValueAnimator?, from: Float, to: Float, ms: Long, late: Long = 0, f: (Float) -> Unit): ValueAnimator? { old?.cancel(); if (ms == 0L) { f(to); return null }
        return ValueAnimator.ofFloat(from, to).apply { duration = ms; startDelay = late; interpolator = PathInterpolator(0.3f, 0f, 0.1f, 1f); addUpdateListener { f(it.animatedValue as Float) }; start() } }

    private fun part(v: Float, from: Float, to: Float) = ((v - from) / (to - from)).coerceIn(0f, 1f)
    private fun at(v: View): IntArray { val p = IntArray(2); v.getLocationInWindow(p); val o = IntArray(2); getLocationInWindow(o); p[0] -= o[0]; p[1] -= o[1]; return p }

    private fun place() {
        visibility = if (form > 0f || stage > 0f) VISIBLE else GONE
        dock.alpha = 1 - part(form, 0f, 0.3f); dock.visibility = if (form >= 0.3f) INVISIBLE else VISIBLE
        // Cuánto tapa el anillo a la charla: bajándolo, aparece.
        val cover = stage * (1 - part(pos, 0.25f, 0.9f)); under.alpha = 1 - cover; under.importantForAccessibility = if (cover > 0.5f) IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS else IMPORTANT_FOR_ACCESSIBILITY_AUTO
        talk.alpha = part(stage, 0.35f, 1f) * (1 - part(pos, 0f, 0.35f)); talk.translationY = height * 0.56f + 24 * resources.displayMetrics.density * (1 - stage) + a.dp(60) * pos; talk.visibility = if (talk.alpha > 0f) VISIBLE else INVISIBLE
        for ((b, from) in listOf(keys to 0.6f, end to 0.45f)) { b.alpha = part(form, from, 0.95f); if (b !== keys) { b.scaleX = 0.4f + 0.6f * b.alpha; b.scaleY = b.scaleX } }
        // Con el anillo abajo, lo que está haciendo va arriba de él.
        line.alpha = part(form, 0.6f, 1f); line.translationY = -a.dp(98) * pos; (under as? Fading)?.sunk = form * pos
        // El micrófono sale de donde estaba el botón de hablar.
        if (width > 0 && main.width > 0) { val p = at(main); val back = 1 - form; mic.translationX = (p[0] + main.width / 2f - (mic.left + mic.width / 2f)) * back; mic.translationY = (p[1] + main.height / 2f - (mic.top + mic.height / 2f)) * back; val z = 1 - (1 - main.width / mic.width.coerceAtLeast(1).toFloat()) * back; mic.scaleX = z; mic.scaleY = z }
        mic.alpha = part(form, 0f, 0.12f); invalidate()
    }
    override fun onLayout(c: Boolean, l: Int, t: Int, r: Int, b: Int) { super.onLayout(c, l, t, r, b); talk.setPadding(a.dp(28), 0, a.dp(28), 0); if (visibility == VISIBLE) place() }

    override fun onDraw(k: Canvas) {
        val moves = ValueAnimator.areAnimatorsEnabled(); val t = if (moves) SystemClock.uptimeMillis() % 3_600_000 / 1000f else 2f; val s = State.now
        if (stage > 0f) { gray += ((if (s.muted) 1f else 0f) - gray) * if (moves) 0.2f else 1f; level += ((if (s.muted) 0f else loud.of(max(State.level, State.voiceLevel))) - level) * 0.35f; val r = ringR(); ring.draw(k, width / 2f, ringY(), r * (0.8f + 0.2f * stage), if (s.muted) t * 0.25f else t, level, stage * (1 - 0.35f * gray), gray)
            if (!s.muted && s.phase != Phase.THINKING) pulse(k, width / 2f, mic.top + mic.height / 2f, mic.width / 2f, resources.displayMetrics.density, t, level, stage, ink) }
        // El cuadro del mensaje, achicándose hasta el botón del teclado.
        if (form > 0f && form < 1f) { val p = at(box)
            fun mix(x: Float, y: Float) = x + (y - x) * form
            shell.set(mix(p[0].toFloat(), keys.left.toFloat()), mix(p[1].toFloat(), keys.top.toFloat()), mix((p[0] + box.width).toFloat(), keys.right.toFloat()), mix((p[1] + box.height).toFloat(), keys.bottom.toFloat()))
            ink.color = Tint.alpha(Tint.mix(a.panel, SHELL, form), (255 * part(form, 0f, 0.2f)).toInt()); val c = 28 * resources.displayMetrics.density; k.drawRoundRect(shell, c, c, ink) }
        if (stage > 0f && isShown && moves) postInvalidateDelayed(33)
    }
    override fun onDetachedFromWindow() { super.onDetachedFromWindow(); forming?.cancel(); staging?.cancel(); sinking?.cancel() }
    private companion object { const val SHELL = 0xFF36343B.toInt() }
}

/** La charla, que se desvanece abajo cuando está el anillo, sin tapar la luz del borde. */
internal class Fading(private val a: MainActivity) : ScrollView(a) {
    var sunk = 0f; set(v) { if (field != v) { field = v; invalidate() } }
    private val p = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT) }
    private val g by lazy { LinearGradient(0f, 0f, 0f, a.dp(70).toFloat(), 0, 0xFF000000.toInt(), Shader.TileMode.CLAMP) }
    override fun draw(k: Canvas) { if (sunk <= 0f) { super.draw(k); return }
        val b = (scrollY + height).toFloat(); val n = k.saveLayer(0f, scrollY.toFloat(), width.toFloat(), b, null); super.draw(k)
        val y = b - a.dp(300); k.translate(0f, y); p.shader = g; p.alpha = (255 * sunk).toInt(); k.drawRect(0f, 0f, width.toFloat(), b - y, p); k.restoreToCount(n) }
}
