package de.bauchgefuehl.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** Prüft GitHub-Releases auf eine neuere Version und installiert die APK. */
object Updater {
    data class Release(val version: String, val notes: String, val apkUrl: String, val size: Long)

    /** Kurze Stichpunkte aus dem Release-Text; Überschriften, Links und GitHub-Zusätze fallen weg. */
    fun news(body: String): List<String> = body.lines().map { it.trim() }
        .filter { it.isNotBlank() && !it.startsWith("#") && !it.startsWith("<!--") && "Full Changelog" !in it && "http" !in it }
        .map { it.removePrefix("- ").removePrefix("* ").removePrefix("• ").replace("**", "").trim() }
        .filter { it.isNotBlank() }.take(4)

    val repo: String get() = BuildConfig.UPDATE_REPO
    val enabled get() = repo.isNotBlank()

    private fun parts(v: String) = v.trim().removePrefix("v").split('.', '-').map { it.toIntOrNull() ?: 0 } + listOf(0, 0, 0)
    fun newer(a: String, b: String): Boolean { // a > b ?
        val x = parts(a); val y = parts(b)
        for (i in 0 until 3) if (x[i] != y[i]) return x[i] > y[i]
        return false
    }

    suspend fun check(): Release? = withContext(Dispatchers.IO) {
        if (!enabled) return@withContext null
        val c = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json"); c.setRequestProperty("User-Agent", "Bauchgefuehl-Android")
        c.connectTimeout = 10000; c.readTimeout = 15000
        try {
            if (c.responseCode != 200) return@withContext null
            val j = JSONObject(c.inputStream.bufferedReader().readText())
            val tag = j.optString("tag_name")
            val assets = j.optJSONArray("assets") ?: return@withContext null
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }.firstOrNull { it.optString("name").endsWith(".apk") } ?: return@withContext null
            val r = Release(tag.removePrefix("v"), j.optString("body"), apk.getString("browser_download_url"), apk.optLong("size"))
            if (newer(r.version, BuildConfig.VERSION_NAME)) r else null
        } finally { c.disconnect() }
    }

    /** Lädt die APK herunter; [progress] bekommt 0..1. */
    suspend fun download(ctx: Context, r: Release, progress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, "Bauchgefuehl-${r.version}.apk")
        val c = URL(r.apkUrl).openConnection() as HttpURLConnection
        c.instanceFollowRedirects = true; c.setRequestProperty("User-Agent", "Bauchgefuehl-Android")
        try {
            val total = c.contentLengthLong.takeIf { it > 0 } ?: r.size
            c.inputStream.use { inp -> f.outputStream().use { out ->
                val buf = ByteArray(64 * 1024); var done = 0L
                while (true) { val n = inp.read(buf); if (n < 0) break; out.write(buf, 0, n); done += n; if (total > 0) progress(done.toFloat() / total) }
            } }
        } finally { c.disconnect() }
        f
    }

    fun canInstall(ctx: Context) = Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(ctx: Context) = ctx.startActivity(
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    fun install(ctx: Context, f: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
