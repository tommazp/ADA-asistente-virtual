package app.ada.movil

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Looper
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.*
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.*
import java.io.*
import java.time.Duration

@RunWith(RobolectricTestRunner::class) @Config(sdk = [35], qualifiers = "es-w411dp-h891dp-420dpi")
class NuevaTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun idle(ms: Long = 100) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    @Before fun up() { UiTest().up(); app.filesDir.mkdirs(); ShadowSettings.setCanDrawOverlays(true); Store(app).on = true; Sleeper.Companion::class.java.name; Sleeper::class.java.getDeclaredField("last").apply { isAccessible = true }.setLong(null, 0L) }

    /** Reiniciado: no escucha nada hasta que desbloquean, y ahí la despierta con algo a la vista. */
    @Test fun trasReiniciar() {
        val g = shadowOf(app.getSystemService(KeyguardManager::class.java)); g.setKeyguardLocked(true)
        UpdatedReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED)); assertEquals(Sleeper::class.java.name, shadowOf(app).nextStartedService.component!!.className)
        val c = Robolectric.buildService(Sleeper::class.java).create(); c.get().onStartCommand(Intent(), 0, 1); idle(20_000); assertNull("bloqueado espera", shadowOf(app).nextStartedActivity); assertNull(shadowOf(app).nextStartedService)
        g.setKeyguardLocked(false); app.sendBroadcast(Intent(Intent.ACTION_USER_PRESENT)); idle(1000); assertEquals(WakeActivity::class.java.name, shadowOf(app).nextStartedActivity.component!!.className)
        shadowOf(app).grantPermissions(android.Manifest.permission.RECORD_AUDIO); val w = Robolectric.buildActivity(WakeActivity::class.java).setup(); assertEquals(AdaService::class.java.name, shadowOf(app).nextStartedService.component!!.className); idle(700); assertTrue(w.get().isFinishing)
        // Si no hay caso, no insiste para siempre: deja un aviso.
        idle(30_000); assertTrue(shadowOf(c.get()).isStoppedBySelf); assertNotNull(shadowOf(app.getSystemService(NotificationManager::class.java)).getNotification(2)); c.destroy()
    }
    @Test fun apagadaNoVuelve() { Store(app).on = false; UpdatedReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED)); assertNull(shadowOf(app).nextStartedService); assertFalse(Sleeper.start(app)) }

    private fun mini(code: Int): ByteArray { val o = ByteArrayOutputStream(); DataOutputStream(o).run { write("ADAMINI1".toByteArray()); writeUTF("3.3.1"); writeUTF("3.3.2"); writeInt(code); writeLong(5); write(ByteArray(32)); writeLong(5); write(ByteArray(32)); write(ByteArray(9)) }; return o.toByteArray() }
    private fun said() = (ShadowAlertDialog.getLatestDialog() as? android.app.AlertDialog)?.let { shadowOf(it).message?.toString() }
    @Test fun actualizacionChica() {
        val a = Robolectric.buildActivity(MainActivity::class.java).setup().get(); idle(); val u = Uri.parse("content://prueba/x");
        fun give(b: ByteArray): Boolean { var other = false; shadowOf(app.contentResolver).registerInputStream(u, ByteArrayInputStream(b)); Fresh.take(a, listOf(u)) { other = true }; Thread.sleep(500); idle(); return other }
        assertTrue("un archivo común sigue su camino", give("hola, soy un texto".toByteArray())); assertTrue(give("ho".toByteArray())); assertNull(said())
        assertFalse(give("ADAMINI1roto".toByteArray())); assertTrue(said()!!.contains("roto")); assertFalse(give(mini(0))); assertTrue(said()!!.startsWith("Ya tengo"))
        assertFalse(give(mini(999))); assertTrue("${said()}", said()!!.contains("Permitir de esta fuente")); shadowOf(app.packageManager).setCanRequestPackageInstalls(true); Fresh.back(a); idle(); assertTrue("${said()}", said()!!.contains("3.3.2"))
        (ShadowAlertDialog.getLatestDialog() as android.app.AlertDialog).getButton(android.app.AlertDialog.BUTTON_POSITIVE).performClick(); run { val e = System.currentTimeMillis() + 15000; while (said()?.contains("Este archivo") != true && System.currentTimeMillis() < e) { Thread.sleep(100); idle() }; println("TARDO " + (System.currentTimeMillis() - e + 15000)) }; assertTrue("${said()}", said()!!.contains("Este archivo es para la 3.3.1")); assertTrue(app.packageManager.packageInstaller.mySessions.isEmpty())
        // Tocar el archivo en vez de compartirlo también sirve.
        for (x in listOf(Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/octet-stream"), Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://prueba/ADA.adamini"), "application/x-otro"))) assertTrue("$x", app.packageManager.queryIntentActivities(x.addCategory(Intent.CATEGORY_DEFAULT), android.content.pm.PackageManager.MATCH_DEFAULT_ONLY).any { it.activityInfo.packageName == app.packageName })
        shadowOf(app.contentResolver).registerInputStream(u, ByteArrayInputStream(mini(999))); val z = Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_VIEW).setDataAndType(u, "application/octet-stream")).setup().get(); Thread.sleep(500); idle(); assertTrue("${said()}", said()!!.contains("3.3.2")); z.finish()
        a.open("ajustes"); idle()
        fun all(v: android.view.View): List<android.view.View> = listOf(v) + if (v is android.view.ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()
        assertTrue(all(a.window.decorView).any { (it as? android.widget.TextView)?.text?.toString() == "Elegir la actualización" })
    }
}
