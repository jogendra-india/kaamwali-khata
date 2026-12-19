package com.kaamwalikhata.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.PayMode
import com.kaamwalikhata.app.ui.theme.Khata
import com.kaamwalikhata.app.ui.theme.inkOn
import com.kaamwalikhata.payroll.PayType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.sin
import kotlin.random.Random

/** S8 Pay: the R10 breakdown, the amount paid, and the settlement. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PayScreen(nav: Nav, personId: String, month: YearMonth) {
    val ctx = LocalContext.current
    val c = ctx.container
    val snap by c.snapshot.collectAsStateWithLifecycle()
    val settings by c.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val today = remember { LocalDate.now() }
    var celebrate by remember { mutableStateOf<Long?>(null) }
    var busy by remember { mutableStateOf(false) }
    val undo = LocalUndo.current

    val b = snap?.byId(personId)
    if (b == null) {
        Box(Modifier.fillMaxSize())
        return
    }
    val r = remember(b, month) { b.computeForSettlement(month) }
    val payable = r.payablePaise
    var text by rememberSaveable(payable) { mutableStateOf(if (payable > 0) (payable / 100).toString() else "0") }
    var mode by rememberSaveable { mutableStateOf(PayMode.CASH) }
    val paid = parseRupees(text)
    val final = b.terms.endDate?.let { YearMonth.from(it) == month } == true
    val alreadyClosed = b.isClosed(month)

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Text(
                    if (final) stringResource(R.string.pay_final_title, b.person.name)
                    else stringResource(R.string.pay_title, b.person.name, ctx.monthYear(month)),
                    maxLines = 1,
                )
            },
            navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close)) } },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            KCard {
                Column(Modifier.padding(16.dp)) {
                    PayLines(r)
                }
            }
            if (alreadyClosed && celebrate == null) {
                Surface(color = Khata.colors.present.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.settled_banner), modifier = Modifier.padding(12.dp), color = Khata.colors.presentInk)
                }
                return@Column
            }
            OutlinedTextField(
                value = text,
                onValueChange = { v -> text = v.filter { it.isDigit() }.take(7) },
                label = { Text(stringResource(R.string.amount_paid)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = mode == PayMode.CASH, onClick = { mode = PayMode.CASH }, label = { Text(stringResource(R.string.mode_cash)) })
                FilterChip(selected = mode == PayMode.UPI, onClick = { mode = PayMode.UPI }, label = { Text(stringResource(R.string.mode_upi)) })
            }
            if (mode == PayMode.UPI) UpiPay(b.person.upiId, b.person.name, paid ?: 0L, month)
            val diff = payable - (paid ?: 0L)
            when {
                paid == null -> {}
                payable < 0 && paid == 0L -> Text(stringResource(R.string.owes, rupees(-payable)), color = Khata.colors.absentInk)
                diff > 0 -> Text(stringResource(R.string.pay_less, rupees(diff)), color = MaterialTheme.colorScheme.onSurfaceVariant)
                diff < 0 -> Text(stringResource(R.string.pay_more, rupees(-diff)), color = Khata.colors.warnInk)
            }
            Button(
                enabled = paid != null && !busy,
                onClick = {
                    busy = true
                    scope.launch {
                        val id = c.repo.closeMonth(personId, month, paid ?: 0L, mode, today)
                        busy = false
                        if (id != null) {
                            val amount = paid ?: 0L
                            // Nothing was handed over: no "Settled!" stamp, just say where the money went (no false "paid").
                            if (amount == 0L) {
                                undo?.show(if (payable > 0) ctx.getString(R.string.saved_nothing_paid, rupees(payable)) else ctx.getString(R.string.saved))
                                nav.back()
                            } else {
                                celebrate = amount
                            }
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.paid_button), style = MaterialTheme.typography.titleMedium) }
        }
    }
    celebrate?.let { amount ->
        Celebration(
            amount = amount,
            summary = if (amount < payable) stringResource(R.string.celebrate_partial, rupees(amount), ctx.monthLong(month.monthValue), rupees(payable - amount))
            else stringResource(R.string.celebrate_summary, ctx.monthLong(month.monthValue), rupees(amount)),
            stamp = stringResource(if (amount < payable) R.string.celebrate_stamp_partial else R.string.celebrate_stamp),
            chime = settings?.chimeOn == true,
            onShare = { nav.slip(personId, month, replacePay = true) },
            onClose = { celebrate = null; nav.back() },
        )
    }
}

/** The R10 lines in spec order, ending with "To pay". Also used for the property test of AC-13. */
@Composable
fun PayLines(r: com.kaamwalikhata.payroll.MonthResult) {
    if (r.payType == PayType.MONTHLY) {
        AmountLine(stringResource(R.string.line_salary), rupees(r.basePaise))
        if (r.leaveDeductionPaise != 0L || r.leaveUsedHalf > 0) {
            AmountLine(
                stringResource(R.string.line_deduction),
                if (r.leaveDeductionPaise == 0L) rupees(0) else "−" + rupees(r.leaveDeductionPaise),
                note = stringResource(R.string.line_deduction_note, halves(r.leaveFreeUsedHalf), halves(r.allowanceHalf)),
            )
        }
        if (r.offDayPayPaise != 0L) AmountLine(stringResource(R.string.line_off_day), rupees(r.offDayPayPaise))
    } else {
        AmountLine(stringResource(R.string.line_work_pay), rupees(r.earnedPaise))
    }
    if (r.extrasPaise != 0L) AmountLine(stringResource(R.string.line_extra), rupees(r.extrasPaise))
    if (r.bonusPaise != 0L) AmountLine(stringResource(R.string.line_bonus), rupees(r.bonusPaise))
    if (r.carryInPaise != 0L) AmountLine(stringResource(R.string.line_carry), rupees(r.carryInPaise))
    if (r.recoveryPaise != 0L) AmountLine(stringResource(R.string.line_advance), "−" + rupees(r.recoveryPaise))
    if (r.priorPaymentsPaise != 0L) AmountLine(stringResource(R.string.line_prior), "−" + rupees(r.priorPaymentsPaise))
    HorizontalDivider(Modifier.padding(vertical = 4.dp))
    AmountLine(
        stringResource(R.string.line_payable),
        rupees(r.payablePaise),
        strong = true,
        color = if (r.payablePaise < 0) Khata.colors.absentInk else MaterialTheme.colorScheme.primary,
    )
    if (r.advanceOutstandingAfterPaise > 0) {
        AmountLine(stringResource(R.string.sum_advance_pending), rupees(r.advanceOutstandingAfterPaise))
    }
}

private class Petal(val x: Float, val speed: Float, val sway: Float, val size: Float, val spin: Float, val delay: Float)

/** Marigold petals, a count-up and a stamp, at most 1.5 s, tap to dismiss (AC-29). */
@Composable
private fun Celebration(amount: Long, summary: String, stamp: String, chime: Boolean, onShare: () -> Unit, onClose: () -> Unit) {
    val reduce = animationsOff()
    val progress = remember { Animatable(if (reduce) 1f else 0f) }
    val petals = remember { List(36) { Petal(Random.nextFloat(), 0.7f + Random.nextFloat() * 0.6f, Random.nextFloat() * 40f, 8f + Random.nextFloat() * 10f, Random.nextFloat() * 360f, Random.nextFloat() * 0.3f) } }
    val buzz = thump()
    var done by remember { mutableStateOf(reduce) }
    LaunchedEffect(Unit) {
        buzz()
        if (chime) runCatching {
            val tg = android.media.ToneGenerator(android.media.AudioManager.STREAM_NOTIFICATION, 40)
            tg.startTone(android.media.ToneGenerator.TONE_PROP_ACK, 150)
            delay(200)
            tg.release()
        }
        if (!reduce) progress.animateTo(1f, tween(1400, easing = LinearEasing))
        done = true
    }
    val marigold = Khata.colors.marigold
    val teal = Khata.colors.teal
    Box(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.55f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (!done) done = true
            },
        contentAlignment = Alignment.Center,
    ) {
        if (!done) {
            Canvas(Modifier.fillMaxSize()) {
                val p = progress.value
                petals.forEach { pt ->
                    val t = ((p - pt.delay) / (1f - pt.delay)).coerceIn(0f, 1f)
                    if (t <= 0f) return@forEach
                    val y = -40f + t * pt.speed * (size.height + 80f)
                    val x = pt.x * size.width + sin(t * 9f + pt.x * 6f) * pt.sway
                    rotate(pt.spin + t * 360f, Offset(x, y)) {
                        drawOval(
                            color = if (pt.x > 0.8f) teal else marigold,
                            topLeft = Offset(x - pt.size / 2, y - pt.size),
                            size = Size(pt.size, pt.size * 2),
                            alpha = 1f - t * 0.3f,
                        )
                    }
                }
            }
        }
        Surface(shape = MaterialTheme.shapes.large, modifier = Modifier.padding(24.dp)) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val shown = if (done) amount else (amount * progress.value.coerceIn(0f, 1f)).toLong() / 100 * 100
                BigAmount(shown, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.height(8.dp))
                Surface(
                    color = Khata.colors.present,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.rotate(-6f),
                ) {
                    Text(
                        stamp,
                        color = inkOn(Khata.colors.present),
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(summary, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.height(16.dp))
                Button(onClick = onShare, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.share_slip)) }
                OutlinedButton(onClick = onClose, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.close)) }
            }
        }
    }
}

/**
 * With UPI picked: opens the user's UPI app with the helper's UPI ID and the amount filled in.
 * The money moves only when the user approves it there; Paid then records it here.
 */
@Composable
private fun UpiPay(upiId: String?, name: String, paise: Long, month: YearMonth) {
    val ctx = LocalContext.current
    if (upiId == null) {
        Text(stringResource(R.string.upi_add_id, name), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    var noApp by remember { mutableStateOf(false) }
    OutlinedButton(
        enabled = paise > 0,
        onClick = {
            val note = ctx.getString(R.string.upi_note, ctx.monthYear(month))
            noApp = !Upi.open(ctx, Upi.link(upiId, name, paise, note), ctx.getString(R.string.upi_choose))
        },
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) { Text(stringResource(R.string.upi_pay, rupees(paise), upiId), maxLines = 2) }
    Text(
        stringResource(if (noApp) R.string.upi_no_app else R.string.upi_then_paid),
        style = MaterialTheme.typography.bodySmall,
        color = if (noApp) Khata.colors.absentInk else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
