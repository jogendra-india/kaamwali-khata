package com.kaamwalikhata.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.PayMode
import com.kaamwalikhata.app.data.PersonBundle
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.notify.Reminders
import com.kaamwalikhata.payroll.PayType
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** S9 Slip preview and share. The slip has its own language switch (2.11). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SlipScreen(nav: Nav, personId: String, month: YearMonth) {
    val ctx = LocalContext.current
    val c = ctx.container
    val snap by c.snapshot.collectAsStateWithLifecycle()
    val b = snap?.byId(personId) ?: return
    val household = snap?.household?.name
    var lang by rememberSaveable { mutableStateOf("hi") }
    val model = remember(b, month, lang, household) { slipModel(Reminders.withLanguage(ctx, lang), b, month, household) }
    val text = remember(model) { slipText(model) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.slip_title)) },
            navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close)) } },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(R.string.slip_language), style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = lang == "hi", onClick = { lang = "hi" }, label = { Text("हिन्दी") })
                FilterChip(selected = lang == "en", onClick = { lang = "en" }, label = { Text("English") })
            }
            KCard(color = MaterialTheme.colorScheme.surfaceVariant) {
                // Show *bold* and _italic_ the way WhatsApp will, not as raw marks.
                Text(whatsAppStyled(text), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyLarge)
            }
            Button(
                onClick = { sendWhatsApp(ctx, b.person.phone, text) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.send_whatsapp)) }
            OutlinedButton(
                onClick = { SlipPdf.share(ctx, model, b.person.name, month, b.person.phone) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.send_pdf)) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { copy(ctx, text) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.copy))
                }
                OutlinedButton(onClick = { shareText(ctx, text) }, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.share))
                }
            }
        }
    }
}

/** One line of the slip: a label and its value. */
data class SlipRow(val label: String, val value: String)

/** The slip's content in one language, shared by the WhatsApp text and the PDF so both match S8 (AC-18). */
data class Slip(
    val title: String,
    val household: String?,
    val name: String,
    val month: String,
    val lines: List<SlipRow>,
    val payable: SlipRow,
    val after: List<SlipRow>,
    val notSettled: String?,
    val footer: String,
)

fun slipModel(l: Context, b: PersonBundle, month: YearMonth, household: String?): Slip {
    val s = b.settlementFor(month)
    val r = b.computeForSettlement(month)
    val rows = mutableListOf<SlipRow>()
    fun line(label: String, value: String) { rows += SlipRow(label, value) }
    if (b.isVendor) {
        val unit = b.person.unit ?: QtyUnit.LITRE
        line(l.getString(R.string.slip_qty), l.qtyWithUnit(r.totalQtyMilli, unit))
    } else {
        line(l.getString(R.string.slip_days), l.daysText(s?.daysWorkedHalf ?: r.daysWorkedHalf))
        if ((s?.leaveUsedHalf ?: r.leaveUsedHalf) > 0) line(l.getString(R.string.slip_leave), l.daysText(s?.leaveUsedHalf ?: r.leaveUsedHalf))
    }
    if (r.payType == PayType.MONTHLY) {
        line(l.getString(R.string.line_salary), rupees(s?.baseEarnedPaise ?: r.basePaise))
        val ded = s?.leaveDeductionPaise ?: r.leaveDeductionPaise
        if (ded != 0L) line(l.getString(R.string.line_deduction), "−" + rupees(ded))
        val off = s?.offDayPayPaise ?: r.offDayPayPaise
        if (off != 0L) line(l.getString(R.string.line_off_day), rupees(off))
    } else {
        line(l.getString(R.string.line_work_pay), rupees(r.earnedPaise))
    }
    (s?.extrasPaise ?: r.extrasPaise).takeIf { it != 0L }?.let { line(l.getString(R.string.line_extra), rupees(it)) }
    (s?.bonusPaise ?: r.bonusPaise).takeIf { it != 0L }?.let { line(l.getString(R.string.line_bonus), rupees(it)) }
    (s?.carryInPaise ?: r.carryInPaise).takeIf { it != 0L }?.let { line(l.getString(R.string.line_carry), rupees(it)) }
    (s?.advanceRecoveredPaise ?: r.recoveryPaise).takeIf { it != 0L }?.let { line(l.getString(R.string.line_advance), "−" + rupees(it)) }
    (s?.priorPaymentsPaise ?: r.priorPaymentsPaise).takeIf { it != 0L }?.let { line(l.getString(R.string.line_prior), "−" + rupees(it)) }
    val payable = SlipRow(l.getString(R.string.line_payable), rupees(s?.payablePaise ?: r.payablePaise))
    val after = mutableListOf<SlipRow>()
    var notSettled: String? = null
    if (s != null) {
        val date = Instant.ofEpochMilli(s.closedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        after += SlipRow(l.getString(R.string.slip_paid), rupees(s.paidPaise) + ", " + l.shortDate(date))
        s.mode?.let { after += SlipRow(l.getString(R.string.slip_mode), l.getString(if (it == PayMode.UPI) R.string.mode_upi else R.string.mode_cash)) }
        if (s.advancePendingPaise > 0) after += SlipRow(l.getString(R.string.slip_pending_adv), rupees(s.advancePendingPaise))
        if (s.carryOutPaise != 0L) after += SlipRow(l.getString(R.string.slip_carry), rupees(s.carryOutPaise))
    } else {
        notSettled = l.getString(R.string.slip_not_settled)
        if (r.advanceOutstandingAfterPaise > 0) after += SlipRow(l.getString(R.string.slip_pending_adv), rupees(r.advanceOutstandingAfterPaise))
    }
    return Slip(
        title = l.getString(R.string.pdf_title),
        household = household?.takeIf { it.isNotBlank() },
        name = b.person.name,
        month = l.monthYear(month),
        lines = rows,
        payable = payable,
        after = after,
        notSettled = notSettled,
        footer = l.getString(R.string.slip_footer),
    )
}

/** Builds the WhatsApp text from string resources in the slip's language. Lines match S8 (AC-18). */
fun slipText(l: Context, b: PersonBundle, month: YearMonth, household: String?): String = slipText(slipModel(l, b, month, household))

fun slipText(m: Slip): String {
    val sb = StringBuilder()
    m.household?.let { sb.append("*").append(it).append("*\n") }
    sb.append("*").append(m.name).append("*, ").append(m.month).append("\n\n")
    fun line(label: String, value: String) { sb.append(label).append(": ").append(value).append('\n') }
    m.lines.forEach { line(it.label, it.value) }
    line("*" + m.payable.label + "*", "*" + m.payable.value + "*")
    sb.append('\n')
    m.notSettled?.let { sb.append(it).append('\n') }
    m.after.forEach { line(it.label, it.value) }
    sb.append("\n_").append(m.footer).append("_")
    return sb.toString()
}

// WhatsApp's rule: a mark pair counts only at word edges and must hug non-space text.
private val waMark = Regex("""(?<![\p{L}\p{N}*_])([*_])(\S(?:[^\n]*?\S)?)\1(?![\p{L}\p{N}*_])""")

/** The slip text with WhatsApp's *bold* and _italic_ marks turned into styles, for the preview. */
fun whatsAppStyled(text: String): AnnotatedString = buildAnnotatedString {
    var at = 0
    for (m in waMark.findAll(text)) {
        append(text, at, m.range.first)
        val style = if (m.groupValues[1] == "*") SpanStyle(fontWeight = FontWeight.Bold) else SpanStyle(fontStyle = FontStyle.Italic)
        withStyle(style) { append(m.groupValues[2]) }
        at = m.range.last + 1
    }
    append(text, at, text.length)
}

fun sendWhatsApp(ctx: Context, phone: String?, text: String) {
    if (!phone.isNullOrBlank()) {
        val digits = phone.filter { it.isDigit() }.takeLast(10)
        val uri = Uri.parse("https://wa.me/91$digits?text=" + URLEncoder.encode(text, "UTF-8").replace("+", "%20"))
        val ok = runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri)) }.isSuccess
        if (ok) return
    }
    shareText(ctx, text)
}

fun shareText(ctx: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    runCatching { ctx.startActivity(Intent.createChooser(send, null)) }
}

fun copy(ctx: Context, text: String) {
    val cm = ctx.getSystemService(ClipboardManager::class.java)
    cm?.setPrimaryClip(ClipData.newPlainText("slip", text))
    Toast.makeText(ctx, ctx.getString(R.string.copied), Toast.LENGTH_SHORT).show()
}
