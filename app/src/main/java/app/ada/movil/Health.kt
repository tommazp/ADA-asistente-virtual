package app.ada.movil

import android.content.Context
import android.content.pm.PackageManager
import android.health.connect.AggregateRecordsRequest
import android.health.connect.AggregateRecordsResponse
import android.health.connect.HealthConnectException
import android.health.connect.HealthConnectManager
import android.health.connect.TimeInstantRangeFilter
import android.health.connect.datatypes.SleepSessionRecord
import android.health.connect.datatypes.StepsRecord
import android.os.Build
import android.os.OutcomeReceiver
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.Executors

/** Pasos y sueño de Health Connect, que viene con Android 14 en adelante. Solo mira el total del día, para marcar los hábitos atados a eso. No los guarda ni los manda. */
object Health {
    val PERMISSIONS = arrayOf("android.permission.health.READ_STEPS", "android.permission.health.READ_SLEEP")
    private val pool = Executors.newSingleThreadExecutor()
    fun can() = Build.VERSION.SDK_INT >= 34
    fun allowed(c: Context) = can() && PERMISSIONS.any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }
    /** Marca los hábitos que se miden solos, si ya llegaron. */
    fun pull(c: Context) {
        if (!can() || !Store(c).healthOn || !allowed(c)) return
        val want = Book.get(c).habits.run { left().filter { it.auto.isNotEmpty() } }; if (want.isEmpty()) return
        runCatching { ask(c, want.any { it.auto.startsWith("pasos") }, want.any { it.auto.startsWith("sueño") }) { steps, sleep ->
            want.forEach { h -> val goal = h.auto.substringAfter(':').toLongOrNull() ?: return@forEach; val now = if (h.auto.startsWith("pasos")) steps else sleep
                if (now >= goal && Book.get(c).habits.left().any { it.id == h.id }) { Book.get(c).check(h); Shelf.get(c).did("Marqué ${h.name} con lo que midió el teléfono") } }
        } }.onFailure { Report.note(app.ada.movil.core.Faults.OTHER, "No pude leer Health Connect", it) }
    }
    @android.annotation.TargetApi(34) private fun ask(c: Context, steps: Boolean, sleep: Boolean, done: (Long, Long) -> Unit) {
        val m = c.getSystemService(HealthConnectManager::class.java) ?: return; val z = ZoneId.systemDefault(); val day = LocalDate.now().atStartOfDay(z).toInstant()
        // El sueño de anoche empieza ayer a la tarde.
        val b = AggregateRecordsRequest.Builder<Long>(TimeInstantRangeFilter.Builder().setStartTime(if (sleep && !steps) day.minusSeconds(6 * 3600) else day).setEndTime(Instant.now()).build())
        if (steps) b.addAggregationType(StepsRecord.STEPS_COUNT_TOTAL) else b.addAggregationType(SleepSessionRecord.SLEEP_DURATION_TOTAL)
        m.aggregate(b.build(), pool, object : OutcomeReceiver<AggregateRecordsResponse<Long>, HealthConnectException> {
            override fun onResult(r: AggregateRecordsResponse<Long>) { if (steps) done(r.get(StepsRecord.STEPS_COUNT_TOTAL) ?: 0, 0) else done(0, (r.get(SleepSessionRecord.SLEEP_DURATION_TOTAL) ?: 0) / 60_000)
                if (steps && sleep) runCatching { ask(c, false, true, done) } }
            override fun onError(e: HealthConnectException) { android.util.Log.w("ADA", "salud ${e.errorCode}") }
        })
    }
}
