package app.ada.movil
import android.content.*
import android.view.*
import android.widget.*
import app.ada.movil.core.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
/** El test de transcripción entero, con el reconocedor de verdad y una voz sintética rápida. */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class OidoRealTest {
    private val app get() = RuntimeEnvironment.getApplication(); private val dir = File("/tmp/claude-0/s/441393946194/scratchpad/oido")
    private fun wav(n: String): FloatArray { val b = java.nio.ByteBuffer.wrap(File(dir, "$n.f32").readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); return FloatArray(b.remaining()).also { b.get(it) } }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun texts(v: View) = all(v).filter { it.isShown }.mapNotNull { (it as? TextView)?.text?.toString() }
    private fun idle() { Thread.sleep(20); org.robolectric.shadows.ShadowLooper.idleMainLooper(300, java.util.concurrent.TimeUnit.MILLISECONDS) }
    private fun until(what: String, w: View? = null, f: () -> Boolean) { val e = System.currentTimeMillis() + 15000; while (!f()) { idle(); if (System.currentTimeMillis() > e) fail("$what · ${State.now.phase} ${w?.let(::texts)}") } }
    private fun shot(v: View, n: String) { idle(); val b = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b)); File("$n.png").outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) } }
    @Test fun deCorrido() {
        org.robolectric.shadows.ShadowChoreographer.setPaused(true); org.robolectric.shadows.ShadowChoreographer.setFrameDelay(java.time.Duration.ofMillis(16)); UiTest().up(); app.filesDir.mkdirs(); Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); State.update { State() }
        val s = Store(app); s.name = "Tomi"; s.earFixes = emptyList(); s.earPace = 100; s.earWords = ""; s.clearPrint(); Mind.get(app).reload(); val r = Recognizer(null, "/home/user/ada-android/app/src/main/assets/asr")
        val a = Robolectric.buildService(AdaService::class.java).create().get(); a.onStartCommand(Intent(), 0, 1); until("arranque") { State.now.phase != Phase.LOADING }; println("FASE ${State.now.phase}")
        val seg = object : Segmenter { override fun accept(chunk: FloatArray) {}; override fun speaking() = false; override fun next(): Pair<Long, Int>? = null }; val l = Listener(seg, { "" }, { VoicePrint() }, a)
        for ((n, v) in listOf("listener" to l, "ready" to true, "running" to true, "recognizer" to r, "ears" to ({ x: FloatArray -> r.transcribe(x) }))) AdaService::class.java.getDeclaredField(n).apply { isAccessible = true }.set(a, v)
        State.update { copy(phase = Phase.WAITING) }; val c = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val w = c.window.decorView; c.open("oido"); idle()
        fun press(t: String) { all(w).first { it is Button && it.isShown && it.text.toString() == t }.performClick(); idle() }
        fun hear(n: String) { until("escucha $n", w) { l.capture != null }; val k = l.capture!!; l.capture = null; k(wav(n)) }
        val q = File(dir, "q.txt").readLines()
        fun others() = q.indices.map { Ear.score(q[it], r.transcribe(Listener.margin(wav("q$it")))) }.average()
        val before = others()
        press("Empezar"); for (i in Ear.PHRASES.indices) { until("frase $i", w) { texts(w).any { it == Ear.PHRASES[i] } }; hear("p$i"); until("oyó $i", w) { texts(w).none { "Te escucho" in it } }; if (i == 0) shot(w, "o2-frase") }
        until("las mías", w) { texts(w).any { "entiendo siempre mal" in it } }; all(w).filterIsInstance<EditText>().single().setText("Chascomús"); press("Decirlas"); hear("w0"); until("la otra", w) { "Otra vez" in texts(w) }; hear("w1"); until("resultado", w) { texts(w).any { it.startsWith("Antes:") } || texts(w).any { "Ahora:" in it } }
        shot(w, "o3-resultado"); println("RESULTADO ${texts(w)}"); println("RITMO ${s.earPace} APRENDIO ${s.earFixes}"); println("OTRAS FRASES antes %.0f ahora %.0f".format(before, others())); q.indices.forEach { println("  ${q[it]} -> ${r.transcribe(Listener.margin(wav("q$it")))}") }; assertTrue(others() >= before - 3); assertNull(l.capture)
        // Un llamado escrito y dicho rápido.
        c.open("voz"); idle(); all(w).filterIsInstance<EditText>().single().setText("Qué onda, ADA"); press("Ahora lo digo"); for (i in 0..3) { hear("c$i"); idle() }; until("aprendido", w) { texts(w).any { "Ya aprendí" in it } }; println("LO QUE OYE ${s.loadPrint().phrases} ${Wake.misheard}"); val t = r.transcribe(Listener.margin(wav("c4"))); println("OYE «$t» ${Wake.called(t)}"); val v = s.loadPrint(); println("SUENA ${v.match(wav("c4"))!!.distance} límite ${v.limit}; otra cosa: ${q.indices.map { v.match(wav("q$it"))!!.distance }.min()}"); assertTrue(Wake.called(t) != null || v.match(wav("c4"))!!.distance <= v.limit); assertTrue(q.indices.none { v.match(wav("q$it"))!!.distance <= v.limit })
    }
}
