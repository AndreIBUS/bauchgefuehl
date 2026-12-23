package de.bauchgefuehl.app.report

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/** Schreibt den Arztbericht als PDF, teilt, zeigt oder druckt ihn. */
object ReportExport {
    fun write(ctx: Context, r: DoctorReport): File {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("Bauchgefuehl-Arztbericht") }?.forEach { it.delete() }
        val f = File(dir, r.fileName())
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        PdfDoc(r.blocks(), r.footer()).render(
            begin = { n -> page = doc.startPage(PdfDocument.PageInfo.Builder(Pdf.W.toInt(), Pdf.H.toInt(), n + 1).create()); page!!.canvas },
            end = { doc.finishPage(page) })
        FileOutputStream(f).use { doc.writeTo(it) }
        doc.close()
        return f
    }

    /** Seiten als Bilder (Vorschau, Tests). */
    fun bitmaps(r: DoctorReport, scale: Float = 2f): List<Bitmap> {
        val out = mutableListOf<Bitmap>()
        PdfDoc(r.blocks(), r.footer()).render(
            begin = { val b = Bitmap.createBitmap((Pdf.W * scale).toInt(), (Pdf.H * scale).toInt(), Bitmap.Config.ARGB_8888); out += b; Canvas(b).apply { scale(scale, scale) } },
            end = {})
        return out
    }

    private fun uri(ctx: Context, f: File) = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", f)

    fun share(ctx: Context, f: File, text: String) {
        val i = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri(ctx, f))
            .putExtra(Intent.EXTRA_SUBJECT, "Verdauungstagebuch – Arztbericht").putExtra(Intent.EXTRA_TEXT, text)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Arztbericht teilen"))
    }

    fun view(ctx: Context, f: File): Boolean = runCatching {
        ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri(ctx, f), "application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK))
    }.isSuccess

    fun print(ctx: Context, f: File) {
        val pm = ctx.getSystemService(Context.PRINT_SERVICE) as PrintManager
        pm.print("Arztbericht", object : PrintDocumentAdapter() {
            override fun onLayout(old: PrintAttributes?, new: PrintAttributes, cancel: CancellationSignal?, cb: LayoutResultCallback, extras: Bundle?) {
                if (cancel?.isCanceled == true) { cb.onLayoutCancelled(); return }
                cb.onLayoutFinished(PrintDocumentInfo.Builder(f.name).setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build(), true)
            }
            override fun onWrite(pages: Array<out PageRange>?, dest: ParcelFileDescriptor, cancel: CancellationSignal?, cb: WriteResultCallback) {
                runCatching { FileInputStream(f).use { i -> FileOutputStream(dest.fileDescriptor).use { o -> i.copyTo(o) } } }
                    .onSuccess { cb.onWriteFinished(arrayOf(PageRange.ALL_PAGES)) }.onFailure { cb.onWriteFailed(it.message) }
            }
        }, PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build())
    }
}
