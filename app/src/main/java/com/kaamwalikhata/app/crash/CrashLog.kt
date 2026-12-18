package com.kaamwalikhata.app.crash

import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.content.FileProvider
import com.kaamwalikhata.app.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * Crash reporting with no account and no server: when the app crashes, the stack trace is
 * written to a small file on the phone. Settings shows how many crashes were recorded and
 * can share the file (for example on WhatsApp or email) so the developer can fix it.
 * Only the error and phone model are written, never helpers' names or money.
 */
object CrashLog {
    private const val MAX_BYTES = 64 * 1024
    private const val MARK = "=== crash "

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { record(app, thread.name, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    fun file(ctx: Context) = File(ctx.filesDir, "crash/crash.log")

    fun record(ctx: Context, threadName: String, error: Throwable) {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        val entry = buildString {
            append(MARK).append(ZonedDateTime.now().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME)).append(" ===\n")
            append("app ").append(BuildConfig.VERSION_NAME).append(" (").append(BuildConfig.VERSION_CODE).append(")")
            append(", Android ").append(Build.VERSION.RELEASE).append(" (SDK ").append(Build.VERSION.SDK_INT).append(")")
            append(", ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append('\n')
            append("thread ").append(threadName).append('\n')
            append(trace.take(16 * 1024)).append('\n')
        }
        val f = file(ctx)
        f.parentFile?.mkdirs()
        var text = (if (f.exists()) f.readText() else "") + entry
        // Keep the newest crashes when the file grows past the limit.
        while (text.length > MAX_BYTES) {
            val next = text.indexOf(MARK, startIndex = 1)
            text = if (next > 0) text.substring(next) else text.takeLast(MAX_BYTES)
        }
        f.writeText(text)
    }

    fun count(ctx: Context): Int {
        val f = file(ctx)
        if (!f.exists()) return 0
        return Regex(Regex.escape(MARK)).findAll(f.readText()).count()
    }

    fun clear(ctx: Context) {
        file(ctx).delete()
    }

    /** Shares a copy of the log as a text file through the share sheet. */
    fun share(ctx: Context) {
        val f = file(ctx)
        if (!f.exists()) return
        val copy = File(ctx.cacheDir, "crash/kaamwali-khata-crash-log.txt")
        copy.parentFile?.mkdirs()
        f.copyTo(copy, overwrite = true)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", copy)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Kaamwali Khata crash log")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    }
}
