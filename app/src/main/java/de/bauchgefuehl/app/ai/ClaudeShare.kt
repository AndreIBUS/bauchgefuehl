package de.bauchgefuehl.app.ai

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

/**
 * Kostenloser Weg über das eigene claude.ai-Konto: Foto/Text mit fertiger Anweisung an die Claude-App senden,
 * Antwort dort kopieren und in Bauchgefühl übernehmen. Kein API-Schlüssel nötig.
 */
object ClaudeShare {
    const val PKG = "com.anthropic.claude"
    private const val COPY_HINT = "\n\nAntworte ausschließlich mit dem JSON in einem Codeblock, damit ich es kopieren und in meine App einfügen kann."

    fun installed(c: Context) = runCatching { c.packageManager.getPackageInfo(PKG, 0); true }.getOrDefault(false)

    fun openStore(c: Context) = runCatching {
        c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PKG")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun copy(c: Context, text: String) =
        c.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Anweisung für Claude", text))

    /** Bild (verkleinert) + Anweisung an die Claude-App. Die Anweisung liegt zusätzlich in der Zwischenablage. */
    fun sendImage(c: Context, jpeg: ByteArray, packageMode: Boolean) {
        val f = File(File(c.cacheDir, "photos").apply { mkdirs() }, "fuer-claude.jpg").apply { writeBytes(jpeg) }
        val uri = FileProvider.getUriForFile(c, "${c.packageName}.files", f)
        val prompt = (if (packageMode) ClaudeAi.PROMPT_PACKAGE else ClaudeAi.PROMPT_PHOTO) + COPY_HINT
        copy(c, prompt)
        launch(c, Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TEXT, prompt)
            .apply { clipData = ClipData.newRawUri("", uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) })
    }

    fun sendText(c: Context, prompt: String, wantsJson: Boolean = true) {
        val p = if (wantsJson) prompt + COPY_HINT else prompt
        copy(c, p)
        launch(c, Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, p))
    }

    private fun launch(c: Context, i: Intent) {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (installed(c)) runCatching { c.startActivity(Intent(i).setPackage(PKG)); return }
        c.startActivity(Intent.createChooser(i, "An Claude senden").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Liest Claudes Antwort aus der Zwischenablage (nicht die eigene Anweisung, die dort beim Senden liegt). */
    fun pasted(c: Context): String? = c.getSystemService(ClipboardManager::class.java)?.primaryClip
        ?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(c)?.toString()?.takeIf(::isAnswer)

    /** Sieht der Text wie Claudes JSON-Antwort aus (und nicht wie die Anweisung mit Platzhaltern)? */
    fun isAnswer(t: String) = "komponenten" in t && "{" in t && !t.contains("\"gramm\":Zahl") && !t.contains("Antworte NUR") && !t.contains("Zerlege diese Beschreibung")
}
