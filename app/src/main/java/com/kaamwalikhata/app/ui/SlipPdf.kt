package com.kaamwalikhata.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.kaamwalikhata.app.R
import java.io.File
import java.time.YearMonth

/**
 * The salary slip as a one-page A5 PDF, drawn with the app's Mukta font so Hindi renders
 * properly. The file lives in the app's cache and is shared through a FileProvider.
 */
object SlipPdf {
    private const val W = 420 // A5 in points
    private const val H = 595
    private const val M = 32f
    private const val TEAL = 0xFF0E7C7B.toInt()
    private const val INK = 0xFF1F2328.toInt()
    private const val MUTED = 0xFF5F6368.toInt()
    private const val CREAM = 0xFFFFF8EE.toInt()
    private const val MARIGOLD_SOFT = 0xFFFFE7B3.toInt()
    private const val LINE = 0xFFE3DCCF.toInt()

    const val PAGE_WIDTH = W
    const val PAGE_HEIGHT = H

    /** Draws the page onto any canvas of PAGE_WIDTH x PAGE_HEIGHT; the PDF and the tests share it. */
    fun render(ctx: Context, slip: Slip, canvas: Canvas) {
        draw(canvas, slip, font(ctx, R.font.mukta_regular, Typeface.NORMAL), font(ctx, R.font.mukta_bold, Typeface.BOLD))
    }

    fun write(ctx: Context, slip: Slip, file: File): File {
        val doc = PdfDocument()
        try {
            val page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, 1).create())
            render(ctx, slip, page.canvas)
            doc.finishPage(page)
            file.parentFile?.mkdirs()
            file.outputStream().use { doc.writeTo(it) }
        } finally {
            doc.close()
        }
        return file
    }

    /** Writes the PDF and opens WhatsApp with it, or the share sheet when WhatsApp isn't there. */
    fun share(ctx: Context, slip: Slip, name: String, month: YearMonth, phone: String?) {
        val safe = name.filter { it.isLetterOrDigit() && it.code < 128 }.ifBlank { "slip" }
        val file = write(ctx, slip, File(ctx.cacheDir, "slips/$safe-$month.pdf"))
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val digits = phone?.filter { it.isDigit() }?.takeLast(10)
        for (pkg in listOf("com.whatsapp", "com.whatsapp.w4b")) {
            if (!installed(ctx, pkg)) continue
            val wa = Intent(send).setPackage(pkg)
            if (digits?.length == 10) wa.putExtra("jid", "91$digits@s.whatsapp.net")
            if (runCatching { ctx.startActivity(wa) }.isSuccess) return
        }
        runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    }

    private fun installed(ctx: Context, pkg: String) =
        runCatching { ctx.packageManager.getPackageInfo(pkg, 0) }.isSuccess

    private fun font(ctx: Context, id: Int, style: Int): Typeface =
        runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: Typeface.create(Typeface.DEFAULT, style)

    private fun draw(c: Canvas, slip: Slip, regular: Typeface, bold: Typeface) {
        fun paint(tf: Typeface, size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; textSize = size; this.color = color
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val inner = W - 2 * M

        fill.color = CREAM
        c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), fill)

        // Header band
        fill.color = TEAL
        c.drawRect(0f, 0f, W.toFloat(), 92f, fill)
        var y = 34f
        slip.household?.let {
            val p = paint(regular, 12f, 0xCCFFFFFF.toInt())
            c.drawText(fit(it, p, inner), M, y, p)
            y += 28f
        } ?: run { y += 14f }
        val title = paint(bold, 24f, 0xFFFFFFFF.toInt())
        c.drawText(fit(slip.title, title, inner), M, y + 4f, title)

        // Name and month
        y = 130f
        val name = paint(bold, 20f, INK)
        c.drawText(fit(slip.name, name, inner), M, y, name)
        y += 22f
        val month = paint(regular, 14f, MUTED)
        c.drawText(fit(slip.month, month, inner), M, y, month)
        y += 22f
        divider(c, y, fill)
        y += 28f

        // Lines, label left and value right
        val label = paint(regular, 14f, INK)
        val value = paint(bold, 14f, INK)
        fun row(r: SlipRow, lp: TextPaint, vp: TextPaint) {
            val vw = vp.measureText(r.value)
            c.drawText(r.value, W - M - vw, y, vp)
            c.drawText(fit(r.label, lp, inner - vw - 16f), M, y, lp)
            y += 26f
        }
        slip.lines.forEach { row(it, label, value) }

        // Payable, on a soft marigold band
        y += 6f
        fill.color = MARIGOLD_SOFT
        c.drawRoundRect(RectF(M - 10f, y - 26f, W - M + 10f, y + 14f), 10f, 10f, fill)
        row(slip.payable, paint(bold, 16f, INK), paint(bold, 18f, INK))
        y += 10f

        slip.notSettled?.let {
            val p = paint(regular, 13f, MUTED)
            c.drawText(fit(it, p, inner), M, y, p)
            y += 24f
        }
        if (slip.after.isNotEmpty()) {
            divider(c, y - 12f, fill)
            y += 10f
            val small = paint(regular, 13f, MUTED)
            val smallV = paint(bold, 13f, INK)
            slip.after.forEach { row(it, small, smallV) }
        }

        // Footer
        val foot = paint(regular, 10f, MUTED)
        val fw = foot.measureText(slip.footer)
        c.drawText(slip.footer, (W - fw) / 2f, H - 24f, foot)
    }

    private fun divider(c: Canvas, y: Float, fill: Paint) {
        fill.color = LINE
        c.drawRect(M, y, W - M, y + 1f, fill)
    }

    private fun fit(text: String, p: TextPaint, width: Float): String =
        TextUtils.ellipsize(text, p, width, TextUtils.TruncateAt.END).toString()
}
