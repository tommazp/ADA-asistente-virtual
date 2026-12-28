package app.ada.movil

import android.content.Context
import android.content.res.Resources
import android.graphics.*
import android.util.LruCache
import kotlin.math.*

/** Las fotos de la app: una por mes, una por cada cielo y una de calma. De quién es cada una está en `assets/licencias/Fotos.txt`. */
object Photo {
    private val months = intArrayOf(R.drawable.foto_m_01, R.drawable.foto_m_02, R.drawable.foto_m_03, R.drawable.foto_m_04, R.drawable.foto_m_05, R.drawable.foto_m_06, R.drawable.foto_m_07, R.drawable.foto_m_08, R.drawable.foto_m_09, R.drawable.foto_m_10, R.drawable.foto_m_11, R.drawable.foto_m_12)
    @Volatile private var res: Resources? = null
    private val kept = object : LruCache<Int, Bitmap>(14 shl 20) { override fun sizeOf(key: Int, value: Bitmap) = value.byteCount }
    fun load(c: Context) { if (res == null) res = c.applicationContext.resources }

    fun month(m: Int) = months[(m - 1).coerceIn(0, 11)]
    val calm get() = R.drawable.foto_f_calma
    /** La que corresponde al código del pronóstico. */
    fun sky(code: Int, night: Boolean) = when {
        code >= 95 -> R.drawable.foto_c_tormenta
        code in 71..77 || code in 85..86 -> R.drawable.foto_c_nieve
        code in 51..67 || code in 80..82 -> R.drawable.foto_c_lluvia
        code in 45..48 -> R.drawable.foto_c_niebla
        code == 3 -> R.drawable.foto_c_nublado
        night -> R.drawable.foto_c_noche
        code == 0 -> R.drawable.foto_c_sol
        else -> R.drawable.foto_c_nubes
    }
    private fun of(id: Int): Bitmap? = kept.get(id) ?: res?.let { r -> runCatching { BitmapFactory.decodeResource(r, id, BitmapFactory.Options().apply { inScaled = false }) }.getOrNull() }?.also { kept.put(id, it) }

    /** Llena [f] sin deformarla. [near]: cuánto se acerca. [x] e [y], de -1 a 1: para qué lado mira. */
    fun draw(k: Canvas, f: RectF, id: Int, near: Float = 1f, x: Float = 0f, y: Float = 0f) {
        val b = of(id) ?: return; val z = max(f.width() / b.width, f.height() / b.height) * near; val w = b.width * z; val h = b.height * z
        val l = f.left - (w - f.width()) * (0.5f + 0.5f * x); val t = f.top - (h - f.height()) * (0.5f + 0.5f * y)
        k.save(); k.clipRect(f); k.drawBitmap(b, null, RectF(l, t, l + w, t + h), Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)); k.restore()
    }
    /** Como una cámara que se mueve muy despacio. [s]: segundos que pasaron. */
    fun drift(k: Canvas, f: RectF, id: Int, s: Float) = draw(k, f, id, 1.16f + 0.08f * sin(s * 0.21f), 0.9f * sin(s * 0.17f), 0.8f * sin(s * 0.13f + 0.6f))
    /** Oscurece para que se lea lo que va arriba. */
    fun shade(k: Canvas, f: RectF, top: Int, low: Int) = k.drawRect(f, Paint().apply { shader = LinearGradient(0f, f.top, 0f, f.bottom, top, low, Shader.TileMode.CLAMP) })
}
