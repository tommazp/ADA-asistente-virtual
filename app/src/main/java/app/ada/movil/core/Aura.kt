package app.ada.movil.core

import kotlin.math.*

/** Entrada y salida suaves: nunca aparece ni desaparece en seco. */
class Fade(private val inSeconds: Float = 0.85f, private val outSeconds: Float = 0.6f) {
    var value = 0f; private set
    var shown = false
    val gone get() = !shown && value <= 0f
    fun step(dt: Float) { value = (value + if (shown) dt / inSeconds else -dt / outSeconds).coerceIn(0f, 1f) }
}

/**
 * El reborde de luz. Se calcula en una imagen chica que después se estira: queda
 * suave y casi no cuesta. Llega desde abajo hasta la mitad de la pantalla.
 */
class Glow(val w: Int, val h: Int, corner: Float = 0.05f) {
    private var tint = Tint.now
    val pixels = IntArray(w * h)
    private val depth = FloatArray(w * h)
    private val around = FloatArray(w * h)
    private val rise = FloatArray(w * h)

    init {
        val r = w * corner
        for (y in 0 until h) for (x in 0 until w) {
            val i = y * w + x
            val dx = abs(x + .5f - w / 2f) - (w / 2f - r); val dy = abs(y + .5f - h / 2f) - (h / 2f - r)
            depth[i] = max(0f, -(hypot(max(dx, 0f), max(dy, 0f)) + min(max(dx, dy), 0f) - r)) / w
            around[i] = atan2((y - h / 2f) / h, (x - w / 2f) / w)
            rise[i] = 1f - y / (h - 1f)
        }
    }

    /** [presence] va de 0 a 1; la luz sube desde abajo al entrar y se retira al salir. */
    fun render(t: Float, level: Float, presence: Float) {
        tint = Tint.now
        for (i in pixels.indices) {
            // Solo la mitad de abajo: la de arriba queda libre para la isla.
            val low = ((TOP - rise[i]) / 0.3f).coerceIn(0f, 1f)
            if (low <= 0f) { pixels[i] = 0; continue }
            val d = depth[i]
            val front = ((presence * 1.7f - rise[i]) / 0.7f).coerceIn(0f, 1f)
            val p = front * front * (3 - 2 * front)
            if (p <= 0f) { pixels[i] = 0; continue }
            val a = around[i]
            val wave = 0.5f + 0.25f * sin(2 * a + t * 0.9f) + 0.25f * sin(3 * a - t * 1.3f + 1.7f)
            val wide = (0.035f + 0.055f * wave + 0.07f * level) * (0.35f + 0.65f * p)
            val soft = exp(-d / wide) * (0.62f + 0.25f * level)
            val edge = exp(-d / 0.011f) * (0.55f + 0.45f * wave)
            // La luz que sube desde el borde de abajo, con olas lentas.
            val x = (i % w) / w.toFloat(); val tall = 0.11f + 0.035f * sin(x * 5 + t * 0.8f) + 0.025f * sin(x * 9 - t * 1.1f) + 0.09f * level
            val wash = exp(-rise[i] / tall) * (0.55f + 0.2f * level)
            val sides = (soft + edge).coerceAtMost(1f); val alpha = (1 - (1 - sides) * (1 - wash)) * p * low * low * (3 - 2 * low)
            // Claro en el filo y en algunas zonas; más hondo hacia adentro.
            val c = (edge * 0.75f + 0.55f * (0.5f + 0.5f * sin(a * 2 - t * 0.7f + 0.6f)) * exp(-d / 0.06f)).coerceIn(0f, 1f)
            pixels[i] = mix(alpha, c)
        }
    }

    private companion object { /** Hasta dónde sube, contando desde abajo. */ const val TOP = 0.54f }

    private fun mix(alpha: Float, cream: Float): Int {
        // De la punta honda del degradé al color principal, y de ahí al brillo.
        val c = if (cream < 0.5f) Tint.mix(tint.deep, tint.main, cream * 2) else Tint.mix(tint.main, tint.glow, cream * 2 - 1)
        return (c and 0xFFFFFF) or ((alpha * 255).toInt() shl 24)
    }
}

/**
 * El anillo de puntitos. Cada uno titila a su ritmo, y por el aro corren zonas más brillantes; con la voz se ensancha y se enciende.
 * Las posiciones van de -1 a 1.
 */
class Dots(n: Int = 47) {
    /** Lo que mide cada casillero. */ val cell = 2f / n
    val x: FloatArray; val y: FloatArray; /** El brillo de cada punto, de 0 a 1. */ val v: FloatArray
    private val far: FloatArray; private val turn: FloatArray; private val own: FloatArray
    init {
        val all = (0 until n * n).map { (it % n + .5f) * cell - 1 to (it / n + .5f) * cell - 1 }.filter { (a, b) -> hypot(a, b) in 0.5f..1f }
        x = FloatArray(all.size) { all[it].first }; y = FloatArray(all.size) { all[it].second }; v = FloatArray(all.size)
        far = FloatArray(all.size) { hypot(x[it], y[it]) }; turn = FloatArray(all.size) { atan2(y[it], x[it]) }; own = FloatArray(all.size) { val h = sin(it * 91.7f) * 43758.547f; h - floor(h) }
    }
    fun step(t: Float, level: Float, seen: Float) {
        val mid = (0.74f + 0.05f * level) * (0.8f + 0.2f * seen); val wide = 0.075f + 0.055f * level
        for (i in v.indices) {
            val d = (far[i] - mid) / wide; val run = 0.62f + 0.2f * sin(turn[i] * 2 - t * 0.9f) + 0.18f * sin(turn[i] * 3 + t * 1.3f + 1f)
            val blink = 0.55f + 0.45f * sin(t * (1.2f + 2.6f * own[i]) + own[i] * 40)
            v[i] = (exp(-d * d) * run * blink * (0.95f + 0.75f * level) * seen).coerceIn(0f, 1f)
        }
    }
}

/** Convierte el volumen crudo (0 a 1) en algo que se ve parejo, hable fuerte o bajito. */
class Loudness {
    private var floor = 0.01f
    private var peak = 0.12f
    fun of(raw: Float): Float {
        floor += (raw - floor) * (if (raw < floor) 0.2f else 0.002f)
        peak = max(raw, peak * 0.997f).coerceAtLeast(0.06f)
        return ((raw - floor * 1.6f) / (peak - floor * 1.6f).coerceAtLeast(0.03f)).coerceIn(0f, 1f).pow(0.7f)
    }
}
