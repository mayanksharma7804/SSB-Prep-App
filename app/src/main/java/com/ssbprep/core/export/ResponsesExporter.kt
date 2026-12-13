package com.ssbprep.core.export

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.ssbprep.core.data.content.TatPicture
import com.ssbprep.core.model.TestType
import java.io.ByteArrayOutputStream
import java.io.File

/** One test's prompts and the candidate's typed answers, ready to export. */
data class ExportSection(
    val test: TestType,
    val set: Int,
    val prompts: List<String>,
    val responses: List<String>,
    /** TAT only: the picture for each prompt. */
    val pictures: List<TatPicture> = emptyList(),
)

/** Heading used in the app and in exported files: "WAT Test 3", "SRT Test 2", "SDT". */
fun sectionTitle(test: TestType, set: Int): String = if (test == TestType.SDT) "SDT (Self Description)" else "${test.code} Test $set"

/** Label for item [i] of a section: the WAT word / SRT situation / SDT heading, or "Picture n" for TAT. */
fun itemLabel(test: TestType, i: Int, prompt: String): String =
    if (test == TestType.TAT) "Picture ${i + 1}${if (prompt.startsWith("res:") || prompt.startsWith("file:")) "" else " (blank slide)"}" else prompt

private const val NO_RESPONSE = "(no response)"

/**
 * Turns practice responses into a .txt or .pdf file and saves it to Downloads (or shares it).
 *   WAT Test 3
 *   1. Courage - Courage helps a leader take the first step.
 *   SRT Test 3
 *   1. He was going for his exam when ...
 *      Response: Took a lift from ...
 */
object ResponsesExporter {

    fun toText(sections: List<ExportSection>): String = buildString {
        appendLine("SSB Prep · Your responses")
        sections.forEach { s ->
            appendLine()
            appendLine(sectionTitle(s.test, s.set))
            appendLine("=".repeat(sectionTitle(s.test, s.set).length))
            s.prompts.forEachIndexed { i, p ->
                val r = s.responses.getOrNull(i).orEmpty().trim().ifBlank { NO_RESPONSE }
                when (s.test) {
                    TestType.WAT -> appendLine("${i + 1}. $p - $r")
                    else -> {
                        appendLine("${i + 1}. ${itemLabel(s.test, i, p)}")
                        appendLine("   Response: $r")
                        appendLine()
                    }
                }
            }
        }
    }

    fun toPdf(context: Context, sections: List<ExportSection>): ByteArray {
        val w = PdfWriter()
        w.paragraph("SSB Prep · Your responses", w.title)
        sections.forEach { s ->
            w.space(14f)
            w.paragraph(sectionTitle(s.test, s.set), w.heading)
            w.space(6f)
            s.prompts.forEachIndexed { i, p ->
                val r = s.responses.getOrNull(i).orEmpty().trim()
                when (s.test) {
                    TestType.WAT -> w.paragraph("${i + 1}. $p - ${r.ifBlank { NO_RESPONSE }}", w.body)
                    TestType.TAT -> {
                        w.paragraph("${i + 1}. ${itemLabel(s.test, i, p)}", w.bold)
                        s.pictures.getOrNull(i)?.let { loadBitmap(context, it) }?.let { w.image(it) }
                        w.paragraph(r.ifBlank { NO_RESPONSE }, w.body)
                        w.space(8f)
                    }
                    else -> {
                        w.paragraph("${i + 1}. $p", w.bold)
                        w.paragraph("Response: ${r.ifBlank { NO_RESPONSE }}", w.body, indent = 14f)
                        w.space(6f)
                    }
                }
            }
        }
        return w.finish()
    }

    /** Saves to the public Downloads folder (Android 10+). Returns the file's Uri, or null if not possible. */
    fun saveToDownloads(context: Context, fileName: String, mime: String, bytes: ByteArray): Uri? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/SSB Prep")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        return runCatching {
            resolver.openOutputStream(uri)!!.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Downloads.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            uri
        }.getOrElse {
            resolver.delete(uri, null, null)
            null
        }
    }

    /** Writes to the app's cache and returns a share intent (any app: Drive, WhatsApp, Gmail, Files…). */
    fun shareIntent(context: Context, fileName: String, mime: String, bytes: ByteArray): Intent {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }
        val file = File(dir, fileName).apply { writeBytes(bytes) }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(send, "Share responses").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    private fun loadBitmap(context: Context, p: TatPicture): Bitmap? = runCatching {
        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
        when (p) {
            is TatPicture.Resource -> BitmapFactory.decodeResource(context.resources, p.resId, opts)
            is TatPicture.LocalFile -> BitmapFactory.decodeFile(p.path, opts)
            TatPicture.Blank -> null
        }
    }.getOrNull()
}

/** Minimal A4 PDF writer: wrapped paragraphs that flow across pages, plus images. */
private class PdfWriter {
    private val pageW = 595
    private val pageH = 842
    private val margin = 48f
    private val contentW = pageW - 2 * margin
    private val doc = PdfDocument()
    private var pageNo = 0
    private var page: PdfDocument.Page? = null
    private var y = 0f

    val title = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 18f; typeface = Typeface.DEFAULT_BOLD; color = Color.rgb(37, 99, 235) }
    val heading = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 15f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
    val bold = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 11f; typeface = Typeface.DEFAULT_BOLD; color = Color.BLACK }
    val body = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 11f; color = Color.rgb(30, 30, 30) }

    private fun canvas(): Canvas {
        page?.let { return it.canvas }
        pageNo++
        page = doc.startPage(PdfDocument.PageInfo.Builder(pageW, pageH, pageNo).create())
        y = margin
        return page!!.canvas
    }

    private fun newPage() {
        page?.let { doc.finishPage(it) }
        page = null
        canvas()
    }

    fun space(h: Float) {
        canvas()
        y += h
    }

    fun paragraph(text: String, paint: TextPaint, indent: Float = 0f) {
        val c0 = canvas()
        val width = (contentW - indent).toInt()
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(2f, 1f).build()
        var c = c0
        for (line in 0 until layout.lineCount) {
            val top = layout.getLineTop(line).toFloat()
            val bottom = layout.getLineBottom(line).toFloat()
            if (y + (bottom - top) > pageH - margin) {
                newPage()
                c = canvas()
            }
            c.save()
            c.translate(margin + indent, y - top)
            c.clipRect(0f, top, width.toFloat(), bottom)
            layout.draw(c)
            c.restore()
            y += bottom - top
        }
        y += 3f
    }

    fun image(b: Bitmap) {
        val maxW = contentW * 0.7f
        val maxH = 230f
        val scale = minOf(maxW / b.width, maxH / b.height)
        val w = b.width * scale
        val h = b.height * scale
        if (y + h > pageH - margin) newPage()
        canvas().drawBitmap(b, null, RectF(margin, y, margin + w, y + h), null)
        y += h + 6f
        b.recycle()
    }

    fun finish(): ByteArray {
        if (page == null) canvas()
        doc.finishPage(page!!)
        val out = ByteArrayOutputStream()
        doc.writeTo(out)
        doc.close()
        return out.toByteArray()
    }
}
