package app.ada.movil

import android.app.Application
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.junit.Assert.*
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import org.robolectric.shadows.*
import java.io.File

/** 3.9: leer archivos adentro, silenciarse, compartir la pantalla. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class Nueve1Test {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun idle(ms: Long = 60) { ShadowLooper.idleMainLooper(ms, java.util.concurrent.TimeUnit.MILLISECONDS) }
    private fun all(v: View): List<View> = listOf(v) + ((v as? ViewGroup)?.let { g -> (0 until g.childCount).flatMap { all(g.getChildAt(it)) } } ?: emptyList())
    private fun until(what: String, f: () -> Boolean) { val end = System.currentTimeMillis() + 9000; while (!f()) { if (System.currentTimeMillis() > end) throw AssertionError(what); Thread.sleep(20); idle(30) } }
    private fun shot(v: View, name: String) { val m = app.resources.displayMetrics; v.measure(View.MeasureSpec.makeMeasureSpec(m.widthPixels, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(m.heightPixels, View.MeasureSpec.EXACTLY)); v.layout(0, 0, m.widthPixels, m.heightPixels); idle(); val b = Bitmap.createBitmap(m.widthPixels, m.heightPixels, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File(System.getProperty("user.dir"), "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }

    @Test fun lector() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle()
        fun save(n: String, b: ByteArray) = a.mind.files.add(n, "", b).first()
        fun open(n: String, b: ByteArray, k: String, ok: (View) -> Boolean): View { a.read(save(n, b)); idle(); val v = ShadowDialog.getLatestDialog().window!!.decorView; until("$n no abrió") { shot(v, k); ok(v) }; idle(600); shot(v, k); return v }
        fun says(v: View, t: String) = all(v).any { (it as? TextView)?.text?.contains(t) == true }
        val md = "# Compras del mes\n\nLo **importante** primero:\n\n- Yerba\n- Pan\n\n| Cosa | Precio |\n|---|---|\n| Yerba | 4200 |\n| Pan | 1500 |\n\n## Después\n\nVer `lista.txt` y [la web](https://example.com).\n\n```\nval x = 1\n```\n"
        val v = open("notas.md", md.toByteArray(), "z0-md") { says(it, "Compras del mes") }; assertTrue(says(v, "4200")); assertFalse("sin numerales", says(v, "# Compras")); all(v).first { it.contentDescription == "Volver a la charla" }.performClick(); idle(); assertFalse(ShadowDialog.getLatestDialog().isShowing)
        open("nota.txt", "Che, acordate:\n2 más 2 es 4.\n\nOtro párrafo.".toByteArray(), "z1-txt") { says(it, "2 más 2 es 4.") }
        open("gastos.csv", "Mes,Total\nEnero,100\nFebrero,250\n".toByteArray(), "z2-csv") { says(it, "Febrero") }
        open("a.kt", "fun main() {\n    println(1)\n}".toByteArray(), "z3-kt") { says(it, "println") }
        open("vacio.txt", ByteArray(0), "z4-vacio") { says(it, "Abrir en otra app") }
        // Lo que no se puede leer ofrece lo de siempre.
        assertFalse(Visor.reads("tema.mp3")); assertFalse(Visor.reads("a.zip")); assertTrue(Visor.reads("informe.pdf"))
        val big = (1..9000).joinToString("\n") { "renglón $it" }; val c = Visor.cut(big); assertEquals("no se pierde nada", big, c.joinToString("\n")); assertTrue(c.size > 5)
    }
    @Test fun silencioYPantalla() {
        val c = Robolectric.buildService(AdaService::class.java); val s = c.get(); shadow(s)
        State.update { State() }; s.pause(true); assertTrue(State.now.muted); s.pause(false); assertFalse(State.now.muted)
        // Sin ser la asistente del teléfono no puede: lo dice y no queda prendida.
        assertFalse(s.share(true)); assertFalse(State.now.sharing); assertTrue(s.share(false))
        assertFalse(Store(app).shareCalls); assertEquals(0.0, Store(app).rhythm, 0.001)
    }
    private fun shadow(s: AdaService) { Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO) }
}
