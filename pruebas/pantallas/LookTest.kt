package app.ada.movil
import android.graphics.*
import android.view.*
import android.widget.*
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
import java.io.File
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "es-w411dp-h891dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
class LookTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Before fun up() { UiTest().up() }
    private fun all(v: View): List<View> = listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
    private fun idle() { repeat(3) { org.robolectric.shadows.ShadowLooper.idleMainLooper(500, java.util.concurrent.TimeUnit.MILLISECONDS) } }
    private fun shot(v: View, n: String) { idle(); val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); File(System.getProperty("user.dir"), "$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 90, it) } }
    @Test fun pantallas() {
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO)
        val s = Store(app); s.providerKey("groq", "x"); s.name = "Tomi"
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); val root = { a.window.decorView }
        fun view(d: String) = all(root()).first { it.contentDescription?.toString() == d }
        State.update { copy(phase = Phase.WAITING) }; shot(root(), "n1-inicio")
        State.add(Message(true, "¿Qué me conviene para el finde?"))
        State.add(Message(false, "Tenés tres opciones:\n\n1. **Costanera:** el sábado va a estar lindo y es [gratis](https://ejemplo.com/a).\n2. **Cine:** hay función a las ocho, ideal si llueve.\n3. **Quedarte:** pedís algo y ven una peli.\n\nYo iría con la primera.", listOf("Pronóstico del Servicio Meteorológico" to "https://ejemplo.com")))
        shot(root(), "n2-charla")
        State.update { copy(phase = Phase.THINKING, partial = "Mirá, te cuento. **Primero** conviene") }; shot(root(), "n3-escribiendo")
        State.update { copy(phase = Phase.WAITING, partial = "", asking = AdaService.CHAMIGO_ASKS + "¿Confirmo el turno con el oculista el 12 de marzo a las 10?") }
        State.add(Message(false, "¿Confirmo el turno con el oculista el 12 de marzo a las 10?", from = "Duet")); shot(root(), "n4-pregunta")
        State.update { copy(asking = null, errands = listOf(Errand(1.8e12.toLong(), "Duet", "Agendá una cita al oculista el 12 de marzo", "Enviado"), Errand(1.8e12.toLong(), "Claude Code", "Arreglá el login", "Falta un toque tuyo"))) }
        view("Tareas").performClick(); shot(root(), "n5-actividad")
        assertFalse(all(root()).any { it.contentDescription == "Atajos y apps" }); a.open("atajos"); shot(root(), "n6-atajos")
        a.write("Claude Code, "); idle(); val input = all(root()).filterIsInstance<EditText>().single(); assertEquals("Claude Code, ", input.text.toString()); shot(root(), "n7-escribir")
        Shadows.shadowOf(app).clearStartedServices()
        input.setText("Hola"); view("Enviar").performClick(); assertEquals("", input.text.toString())
        generateSequence { Shadows.shadowOf(app).nextStartedService }.toList().let { l -> assertTrue(l.any { it.action == "say" && it.getStringExtra("text") == "Hola" }) }
        view("Archivos, imágenes y atajos").performClick(); idle(); val d = org.robolectric.shadows.ShadowDialog.getLatestDialog(); assertTrue(d.isShowing); shot(d.window!!.decorView, "n8-hoja"); d.dismiss()
        val small = all(root()).filter { it.isShown && it.hasOnClickListeners() && it.width > 0 && (it.width < 46 * 3 - 3 || it.height < 46 * 3 - 3) }; assertEquals("botones chicos", emptyList<String>(), small.map { "${it.contentDescription} ${it.width}x${it.height}" })
        s.trusted = listOf("com.x"); s.codeToken = "secreto-123"; assertEquals("secreto-123", s.codeToken); assertFalse(app.getSharedPreferences("ada", 0).all.values.any { "secreto" in it.toString() })
        s.shortcuts = listOf("A" to "Chamigo, "); assertEquals(listOf("A" to "Duet, "), s.shortcuts); s.errands = listOf(Errand(1, "a", "b", "c", "d")); assertEquals("d", s.errands[0].link)
    }
}
