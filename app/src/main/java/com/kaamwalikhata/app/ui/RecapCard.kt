package com.kaamwalikhata.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.kaamwalikhata.app.R
import java.io.File

/**
 * The monthly recap as a square picture for WhatsApp, with the app's footer (spec 5.x, "Aapka
 * mahina": a Share button makes a picture card). Drawn with Mukta so Hindi renders properly.
 */
object RecapCard {
    const val SIZE = 1080
    private const val TEAL = 0xFF0C7473.toInt()
    private const val INK = 0xFF1F2328.toInt()
    private const val CREAM = 0xFFFFF8EE.toInt()
    private const val MARIGOLD = 0xFFFFB627.toInt()
    private const val MARIGOLD_SOFT = 0xFFFFE7B3.toInt()

    /** What the card says, already in the user's language. */
    data class Content(
        val title: String,
        val headline: String,
        val sub: String,
        val lines: List<String>,
        val footer: String,
    )

    fun render(ctx: Context, content: Content): Bitmap {
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), content, font(ctx, R.font.mukta_regular, Typeface.NORMAL), font(ctx, R.font.mukta_bold, Typeface.BOLD))
        return bmp
    }

    fun write(ctx: Context, content: Content, file: File): File {
        val bmp = render(ctx, content)
        file.parentFile?.mkdirs()
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return file
    }

    /** Saves the picture in the app's cache and opens the share sheet (WhatsApp is usually first). */
    fun share(ctx: Context, content: Content, name: String) {
        val file = write(ctx, content, File(ctx.cacheDir, "recaps/$name.png"))
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    }

    private fun font(ctx: Context, id: Int, style: Int): Typeface =
        runCatching { ResourcesCompat.getFont(ctx, id) }.getOrNull() ?: Typeface.create(Typeface.DEFAULT, style)

    private fun draw(c: Canvas, k: Content, regular: Typeface, bold: Typeface) {
        fun paint(tf: Typeface, size: Float, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = tf; textSize = size; this.color = color
        }
        val w = SIZE.toFloat()
        val m = 80f
        c.drawColor(CREAM)
        // Teal band with the title.
        val band = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = TEAL }
        c.drawRect(0f, 0f, w, 220f, band)
        val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MARIGOLD }
        c.drawCircle(w - m - 40f, 110f, 40f, dot)
        fun fit(text: String, p: TextPaint, max: Float) = TextUtils.ellipsize(text, p, max, TextUtils.TruncateAt.END).toString()
        val titleP = paint(bold, 64f, 0xFFFFFFFF.toInt())
        c.drawText(fit(k.title, titleP, w - 2 * m - 120f), m, 135f, titleP)

        // Headline in a soft marigold panel.
        var y = 300f
        val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = MARIGOLD_SOFT }
        c.drawRoundRect(RectF(m - 24f, y - 40f, w - m + 24f, y + 220f), 36f, 36f, panel)
        val headP = paint(bold, 72f, INK)
        c.drawText(fit(k.headline, headP, w - 2 * m), m, y + 80f, headP)
        val subP = paint(regular, 48f, INK)
        c.drawText(fit(k.sub, subP, w - 2 * m), m, y + 160f, subP)

        y += 320f
        val lineP = paint(regular, 46f, INK)
        val maxLines = 5
        k.lines.take(maxLines).forEach { line ->
            c.drawText(fit(line, lineP, w - 2 * m), m, y, lineP)
            y += 68f
        }
        if (k.lines.size > maxLines) c.drawText("…", m, y, lineP)

        // Footer.
        val rule = Paint().apply { color = 0xFFE3DCCF.toInt(); strokeWidth = 3f }
        c.drawLine(m, w - 130f, w - m, w - 130f, rule)
        val footP = paint(bold, 40f, TEAL)
        c.drawText(fit(k.footer, footP, w - 2 * m), m, w - 66f, footP)
    }
}
