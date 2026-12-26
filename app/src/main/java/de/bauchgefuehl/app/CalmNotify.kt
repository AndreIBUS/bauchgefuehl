package de.bauchgefuehl.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.bauchgefuehl.app.data.CalmTimer
import de.bauchgefuehl.app.data.Repo
import de.bauchgefuehl.app.data.Stool
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Laufende Stoppuhr „bis wieder Ruhe im Bauch“ als dauerhafte Benachrichtigung – wie der Timer der Uhr-App:
 * Symbol in der Statusleiste, mitlaufende Zeit in der Benachrichtigung und auf dem Sperrbildschirm,
 * mit „Jetzt ist Ruhe“ direkt aus der Benachrichtigung.
 */
object CalmNotify {
    const val CHANNEL = "ruhe"
    const val ACTION_CALM = "de.bauchgefuehl.CALM_STOP"
    const val ACTION_HIDE = "de.bauchgefuehl.CALM_HIDE"
    private const val ID = 45

    private fun channel(c: Context) {
        val ch = NotificationChannel(CHANNEL, "Stoppuhr „Ruhe im Bauch“", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Zeigt die laufende Stoppuhr in der Statusleiste"; setShowBadge(false)
        }
        c.getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
    }

    /** Zeigt oder entfernt die Benachrichtigung passend zum Zustand der Stoppuhr. */
    fun update(c: Context) {
        val r = CalmTimer.load(c)
        if (r == null || CalmTimer.hidden(c)) { NotificationManagerCompat.from(c).cancel(ID); return }
        channel(c)
        val open = PendingIntent.getActivity(c, 5, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val watch = c.getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("watch_calm", false)
        val since = java.time.Instant.ofEpochMilli(r.start).atZone(java.time.ZoneId.systemDefault())
            .format(java.time.format.DateTimeFormatter.ofPattern(if (System.currentTimeMillis() - r.start > 20 * 3_600_000L) "dd.MM. HH:mm" else "HH:mm"))
        val text = "Läuft seit $since Uhr. " + if (r.stoolId != null) "Tippe „Jetzt ist Ruhe“, sobald der Bauch ruhig ist." else "Eintrag noch nicht gespeichert – tippen zum Fertigstellen."
        val b = NotificationCompat.Builder(c, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Bis wieder Ruhe im Bauch")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setWhen(r.start).setShowWhen(true).setUsesChronometer(true)
            .setOngoing(!watch).setLocalOnly(!watch).setOnlyAlertOnce(true).setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .setDeleteIntent(PendingIntent.getBroadcast(c, 7, Intent(c, CalmReceiver::class.java).setAction(ACTION_HIDE), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        if (r.stoolId != null) b.addAction(NotificationCompat.Action(0, "Jetzt ist Ruhe",
            PendingIntent.getBroadcast(c, 6, Intent(c, CalmReceiver::class.java).setAction(ACTION_CALM), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)))
        // Android 16: als „Live-Update“ oben in der Statusleiste anzeigen, wenn das System es erlaubt
        b.extras.putBoolean("android.requestPromotedOngoing", true)
        runCatching { NotificationManagerCompat.from(c).notify(ID, b.build()) }
    }

    /** Nach Neustart von Handy oder App wieder anzeigen. */
    fun restore(c: Context) = update(c)

    /** „Jetzt ist Ruhe“ aus der Benachrichtigung: Minuten im Eintrag speichern und Uhr stoppen. */
    suspend fun stop(c: Context) {
        val r = CalmTimer.load(c) ?: return update(c)
        val id = r.stoolId ?: return update(c)
        val repo = Repo(c)
        val s = repo.entriesOnce().filterIsInstance<Stool>().firstOrNull { it.id == id }
        if (s != null) repo.save(s.copy(duration = CalmTimer.minutes(r)))
        CalmTimer.clear(c)
    }
}

class CalmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == CalmNotify.ACTION_HIDE) { CalmTimer.hide(c); return }
        if (i.action != CalmNotify.ACTION_CALM) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch { try { CalmNotify.stop(c) } finally { pending.finish() } }
    }
}
