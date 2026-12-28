package app.ada.movil
import android.content.*
import android.media.AudioManager
import app.ada.movil.core.*
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.annotation.*
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34])
class MediaTest {
    private val app get() = RuntimeEnvironment.getApplication()
    @Test fun pone() {
        UiTest().up(); for (x in listOf(Hands::class.java, Hands.Companion::class.java)) x.declaredFields.filter { it.name == "instance" }.forEach { it.isAccessible = true; it.set(null, null) }; org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); val s = Store(app); HandsTest().run { install(Phone.MUSIC); install(Phone.YOUTUBE) }
        s.found = listOf("album bocanada\tccccccccccc\tOLAK5uy_abcdefgh\tBocanada", "video dune\tddddddddddd\t\tDune trailer")
        val f = Finder({ "" }, { "" }, { s.found }, { s.found = it }); val p = Phone(app, s, Courier(app, s), f); val sh = Shadows.shadowOf(app)
        fun go(t: String): Pair<String, Intent> { while (sh.nextStartedActivity != null); val a = Fast.parse(t)!!; val r = p.run(a.tool, a.json()); return r to sh.nextStartedActivity }
        Shadows.shadowOf(app.getSystemService(AudioManager::class.java)).setIsMusicActive(true)
        go("Poné el álbum Bocanada").let { (r, i) -> assertEquals("Puse Bocanada.", r); assertEquals(Phone.MUSIC, i.`package`); assertEquals("https://music.youtube.com/watch?v=ccccccccccc&list=OLAK5uy_abcdefgh", i.dataString) }
        go("Poné el video Dune").let { (_, i) -> assertEquals(Phone.YOUTUBE, i.`package`); assertEquals("https://www.youtube.com/watch?v=ddddddddddd", i.dataString) }
        go("Poné Soda Stereo").let { (r, i) -> assertTrue(r, r.startsWith("Todavía no suena nada") && "clave de YouTube" in r); assertEquals("https://music.youtube.com/search?q=Soda%20Stereo", i.dataString) }
        Shadows.shadowOf(app.getSystemService(AudioManager::class.java)).setIsMusicActive(false)
        val t = System.currentTimeMillis(); go("Poné el video Dune").let { (r, _) -> assertTrue(r, "todavía no suena" in r) }; assertTrue(System.currentTimeMillis() - t < 7000)
        // La clave queda cifrada.
        s.youtubeKey = "clave-secreta-yt"; assertEquals("clave-secreta-yt", Store(app).youtubeKey); assertFalse(app.getSharedPreferences("ada", 0).all.values.any { "clave-secreta" in it.toString() })
    }
    @Test fun temporizador() {
        UiTest().up(); for (x in listOf(Hands::class.java, Hands.Companion::class.java)) x.declaredFields.filter { it.name == "instance" }.forEach { it.isAccessible = true; it.set(null, null) }
        org.robolectric.shadows.ShadowSettings.setCanDrawOverlays(true); val s = Store(app); val sh = Shadows.shadowOf(app); while (sh.nextStartedActivity != null);
        val a = Fast.parse("Recordame en veinte minutos sacar la pizza")!!
        assertEquals("Le pedí al reloj un temporizador de 20 minutos para: Sacar la pizza.", Phone(app, s, Courier(app, s)).run(a.tool, a.json())); assertEquals(1200, sh.nextStartedActivity.getIntExtra("android.intent.extra.alarm.LENGTH", 0))
        // Un reloj que no acepta temporizadores, como el de Samsung.
        val sam = object : ContextWrapper(app) { override fun startActivity(i: Intent) { if (i.action == android.provider.AlarmClock.ACTION_SET_TIMER) throw ActivityNotFoundException(); super.startActivity(i) } }
        val r = Phone(sam, s, Courier(app, s)).run(a.tool, a.json()); assertTrue(r, "alarma a las" in r && "Sacar la pizza" in r); assertEquals("Sacar la pizza", sh.nextStartedActivity.getStringExtra("android.intent.extra.alarm.MESSAGE"))
        val e = assertThrows(IllegalArgumentException::class.java) { Phone(sam, s, Courier(app, s)).run("poner_temporizador", JSONObject().put("segundos", 20)) }; assertTrue("menos de un minuto" in e.message!!)
    }
}
