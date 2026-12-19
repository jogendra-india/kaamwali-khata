package com.kaamwalikhata.app.ui

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.data.BackupData
import com.kaamwalikhata.app.data.BackupJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate

/**
 * Two phones, one khata, without a server or an account: the whole khata goes to the other phone
 * as a file (usually on WhatsApp), and that phone combines it with its own (Repository.mergeData).
 */
object FamilyShare {
    suspend fun send(ctx: Context, data: BackupData) {
        val file = withContext(Dispatchers.IO) {
            File(ctx.cacheDir, "share/kaamwali-khata-${LocalDate.now()}.json").apply {
                parentFile?.mkdirs()
                writeText(BackupJson.encode(data, System.currentTimeMillis()), Charsets.UTF_8)
            }
        }
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, ctx.getString(R.string.family_send_text))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching { ctx.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
    }
}
