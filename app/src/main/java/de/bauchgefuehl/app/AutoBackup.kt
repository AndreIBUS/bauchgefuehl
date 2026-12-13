package de.bauchgefuehl.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.work.*
import de.bauchgefuehl.app.data.Repo
import java.util.concurrent.TimeUnit

/**
 * Tägliche automatische Sicherung in eine vom Nutzer gewählte Datei (z. B. auf Google Drive).
 * Die Datei wird jedes Mal überschrieben. Kein Google-Login in der App nötig: Android vermittelt den Zugriff.
 */
object AutoBackup {
    private const val WORK = "auto-backup"
    private fun sp(c: Context) = c.getSharedPreferences("autobackup", Context.MODE_PRIVATE)

    fun uri(c: Context): Uri? = sp(c).getString("uri", null)?.let(Uri::parse)
    fun name(c: Context): String = sp(c).getString("name", "") ?: ""
    fun last(c: Context): Long = sp(c).getLong("last", 0)
    fun error(c: Context): String? = sp(c).getString("error", null)

    /** Datei übernehmen (aus der Dateiauswahl), Zugriff dauerhaft merken, sofort sichern und täglich planen. */
    suspend fun enable(c: Context, uri: Uri, name: String): Boolean {
        runCatching { c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
        sp(c).edit().putString("uri", uri.toString()).putString("name", name).remove("error").apply()
        schedule(c)
        return run(c)
    }

    fun disable(c: Context) {
        uri(c)?.let { u -> runCatching { c.contentResolver.releasePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) } }
        sp(c).edit().clear().apply()
        WorkManager.getInstance(c).cancelUniqueWork(WORK)
    }

    fun schedule(c: Context) {
        if (uri(c) == null) return
        val req = PeriodicWorkRequestBuilder<Worker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.MINUTES)
            .build()
        WorkManager.getInstance(c).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Beim Öffnen nachholen, falls die letzte Sicherung über einen Tag her ist. */
    suspend fun catchUp(c: Context) { if (uri(c) != null && System.currentTimeMillis() - last(c) > 24 * 3_600_000L) run(c) }

    suspend fun run(c: Context): Boolean {
        val u = uri(c) ?: return false
        return runCatching {
            val json = Repo(c.applicationContext).exportJson()
            (c.contentResolver.openOutputStream(u, "wt") ?: error("Datei nicht beschreibbar")).use { it.write(json.toByteArray()) }
        }.fold(
            onSuccess = { sp(c).edit().putLong("last", System.currentTimeMillis()).remove("error").apply(); true },
            onFailure = { sp(c).edit().putString("error", "Sicherung fehlgeschlagen. Bitte die Backup-Datei neu auswählen.").apply(); false },
        )
    }

    class Worker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
        override suspend fun doWork(): Result = if (run(applicationContext) || runAttemptCount >= 3) Result.success() else Result.retry()
    }
}
