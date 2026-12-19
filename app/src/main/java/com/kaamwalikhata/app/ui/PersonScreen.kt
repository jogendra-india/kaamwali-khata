package com.kaamwalikhata.app.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.PersonBundle
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.toDate
import com.kaamwalikhata.app.data.toMonth
import com.kaamwalikhata.app.ui.theme.Khata
import com.kaamwalikhata.app.ui.theme.inkOn
import com.kaamwalikhata.payroll.DayInfo
import com.kaamwalikhata.payroll.MoneyType
import com.kaamwalikhata.payroll.PayType
import com.kaamwalikhata.payroll.Resolved
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** S5 Person detail. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PersonScreen(nav: Nav, personId: String, initialMonth: YearMonth?) {
    val ctx = LocalContext.current
    val c = ctx.container
    val snapState by c.snapshot.collectAsStateWithLifecycle()
    val b = snapState?.byId(personId) ?: return
    val today = remember { LocalDate.now() }
    val current = YearMonth.from(today)
    val startMonth = YearMonth.from(b.terms.startDate)
    val endMonth = b.terms.endDate?.let { YearMonth.from(it) }
    val lastMonth = minOf(current, endMonth ?: current)
    var monthInt by rememberSaveable {
        mutableStateOf((initialMonth ?: if (b.hasLeft) lastMonth else current).let { it.year * 100 + it.monthValue })
    }
    val month = monthInt.toMonth()
    var daySheet by remember { mutableStateOf<LocalDate?>(null) }
    var moneySheet by remember { mutableStateOf<MoneyType?>(null) }
    val readOnly = b.person.archived

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(b.person.name, maxLines = 1) },
            navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close)) } },
            actions = {
                b.person.phone?.let { phone ->
                    IconButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) } }) {
                        Icon(Icons.Filled.Call, stringResource(R.string.call))
                    }
                    IconButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/91$phone"))) } }) {
                        Icon(Icons.AutoMirrored.Filled.Chat, stringResource(R.string.whatsapp))
                    }
                }
                if (!readOnly) {
                    IconButton(onClick = { nav.editPerson(b.id) }) { Icon(Icons.Filled.Edit, stringResource(R.string.edit_person)) }
                }
            },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Header(b, today)
            if (readOnly) {
                Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = MaterialTheme.shapes.small) {
                    Text(stringResource(R.string.past_readonly), modifier = Modifier.fillMaxWidth().padding(12.dp))
                }
            }
            Switcher(
                label = ctx.monthYear(month),
                onPrev = { monthInt = month.minusMonths(1).let { it.year * 100 + it.monthValue } },
                onNext = { monthInt = month.plusMonths(1).let { it.year * 100 + it.monthValue } },
                nextEnabled = month.isBefore(lastMonth),
                prevDesc = stringResource(R.string.prev_month),
                nextDesc = stringResource(R.string.next_month),
            )
            val settlement = b.settlementFor(month)
            val closed = b.isClosed(month)
            if (closed) {
                Surface(color = Khata.colors.present.copy(alpha = 0.15f), shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(stringResource(R.string.settled_banner), color = Khata.colors.presentInk, style = MaterialTheme.typography.titleMedium)
                        settlement?.let {
                            Text(
                                stringResource(R.string.paid_on, ctx.shortDate(Instant.ofEpochMilli(it.closedAt).atZone(ZoneId.systemDefault()).toLocalDate())) +
                                    " · " + rupees(it.paidPaise),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            val result = b.computeLive(month, today)
            if (month.isBefore(startMonth) || !result.employed && result.carryInPaise == 0L && settlement == null) {
                Text(stringResource(R.string.not_employed), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Calendar(b, result.days) { d -> if (!readOnly && !d.isAfter(today) && b.isEmployedOn(d)) daySheet = d }
            Summary(b, month, today)

            if (!readOnly) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { moneySheet = MoneyType.ADVANCE }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.give_advance), textAlign = TextAlign.Center)
                    }
                    OutlinedButton(onClick = { moneySheet = MoneyType.BONUS }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.bonus_extra), textAlign = TextAlign.Center)
                    }
                }
            }
            val payMonth = if (closed) null else if (b.hasLeft) endMonth else month
            when {
                !readOnly && payMonth != null && canSettle(b, payMonth, today) && !closed -> Button(
                    onClick = { nav.pay(b.id, payMonth) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.pay_now), style = MaterialTheme.typography.titleMedium) }
                !readOnly && !closed && payMonth == current -> Text(
                    stringResource(R.string.pay_not_yet),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (settlement != null) {
                FilledTonalButton(onClick = { nav.slip(b.id, month) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(Icons.AutoMirrored.Filled.Send, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.send_whatsapp))
                }
            }
            Activity(b, month, readOnly)
            RateHistory(b)
            Spacer(Modifier.height(24.dp))
        }
    }
    daySheet?.let { d -> DaySheet(b, d) { daySheet = null } }
    moneySheet?.let { t -> MoneySheet(b, t) { moneySheet = null } }
}

@Composable
private fun Header(b: PersonBundle, today: LocalDate) {
    val ctx = LocalContext.current
    val p = b.person
    val rate = rupees(b.rateOn(today))
    val pay = when (p.payType) {
        PayType.MONTHLY -> stringResource(R.string.per_month, rate)
        PayType.DAILY -> stringResource(R.string.per_day, rate)
        PayType.PER_UNIT -> stringResource(R.string.per_unit_line, rate, stringResource((p.unit ?: QtyUnit.LITRE).let { if (it == QtyUnit.HALF_LITRE_PACKET) R.string.unit_litre else it.labelRes() }))
    }
    val off = if (p.weeklyOffMask != 0) ", " + stringResource(R.string.off_on, ctx.offDays(p.weeklyOffMask)) else ""
    Row(verticalAlignment = Alignment.CenterVertically) {
        Avatar(p, 72.dp)
        Spacer(Modifier.width(16.dp))
        Column {
            Text(p.name, style = MaterialTheme.typography.headlineSmall)
            Text(p.role.emoji + " " + stringResource(p.role.labelRes()), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(pay + off, style = MaterialTheme.typography.bodyMedium)
            p.endDate?.let { Text(stringResource(R.string.left_on, ctx.longDate(it.toDate())), style = MaterialTheme.typography.bodySmall) }
        }
    }
}

fun dayColor(r: Resolved, k: com.kaamwalikhata.app.ui.theme.KhataColors): Color? = when (r) {
    Resolved.PRESENT, Resolved.PRESENT_AUTO -> k.present
    Resolved.ABSENT -> k.absent
    Resolved.HALF_DAY -> k.halfDay
    Resolved.PAID_HOLIDAY -> k.paidHoliday
    Resolved.OFF -> k.weeklyOff
    Resolved.OFF_WORKED -> k.offWorked
    else -> null
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Calendar(b: PersonBundle, days: List<DayInfo>, onTap: (LocalDate) -> Unit) {
    val ctx = LocalContext.current
    val k = Khata.colors
    KCard {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach {
                    Text(
                        ctx.weekdayShort(it),
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            val lead = days.firstOrNull()?.date?.dayOfWeek?.value?.minus(1) ?: 0
            val cells: List<DayInfo?> = List(lead) { null } + days
            cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    for (i in 0 until 7) {
                        val info = week.getOrNull(i)
                        // The whole column width and at least 56 dp of height can be tapped, not only the circle.
                        Box(Modifier.weight(1f).heightIn(min = 56.dp), contentAlignment = Alignment.Center) {
                            if (info != null) DayCell(b, info, k) { onTap(info.date) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                listOf(
                    k.present to R.string.present, k.absent to R.string.absent, k.halfDay to R.string.half_day,
                    k.paidHoliday to R.string.paid_holiday, k.weeklyOff to R.string.off_day, k.offWorked to R.string.worked_off_day,
                ).forEach { (col, res) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        StatusDot(col)
                        Spacer(Modifier.width(4.dp))
                        Text(stringResource(res), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(b: PersonBundle, info: DayInfo, k: com.kaamwalikhata.app.ui.theme.KhataColors, onTap: () -> Unit) {
    val col = dayColor(info.resolved, k)
    val auto = info.resolved == Resolved.PRESENT_AUTO
    val faded = info.resolved == Resolved.FUTURE || info.resolved == Resolved.NOT_EMPLOYED
    val label = info.date.dayOfMonth.toString()
    val desc = label + " " + when (info.resolved) {
        Resolved.PRESENT -> stringResource(R.string.present)
        Resolved.PRESENT_AUTO -> stringResource(R.string.present) + " " + stringResource(R.string.auto)
        Resolved.ABSENT -> stringResource(R.string.absent)
        Resolved.HALF_DAY -> stringResource(R.string.half_day)
        Resolved.PAID_HOLIDAY -> stringResource(R.string.paid_holiday)
        Resolved.OFF -> stringResource(R.string.off_day)
        Resolved.OFF_WORKED -> stringResource(R.string.worked_off_day)
        else -> ""
    }
    val shape = if (b.isVendor) RoundedCornerShape(50) else CircleShape
    Box(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(enabled = !faded, onClick = onTap)
            .semantics { contentDescription = desc },
        contentAlignment = Alignment.Center,
    ) {
    // A vendor's day shows the date and the quantity, so its pill is taller to fit both with large text.
    Box(
        Modifier
            .fillMaxWidth()
            .padding(2.dp)
            .aspectRatio(if (b.isVendor) 0.6f else 1f)
            .clip(shape)
            .then(
                when {
                    col == null -> Modifier
                    auto -> Modifier.border(2.dp, col, shape)
                    else -> Modifier.background(col)
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        val textColor = when {
            faded -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
            col != null && !auto -> inkOn(col)
            else -> MaterialTheme.colorScheme.onSurface
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, color = textColor, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            if (b.isVendor && !faded && info.resolved != Resolved.OFF) {
                Text(qty(info.qtyMilli.toLong()), color = textColor, style = MaterialTheme.typography.labelSmall, maxLines = 1, softWrap = false)
            }
        }
    }
    }
}

@Composable
private fun Summary(b: PersonBundle, month: YearMonth, today: LocalDate) {
    val ctx = LocalContext.current
    val s = b.settlementFor(month)
    val r = if (s != null) b.computeForSettlement(month) else b.computeLive(month, today)
    var open by rememberSaveable { mutableStateOf(false) }
    KCard(Modifier.clickable { open = !open }) {
        Column(Modifier.padding(16.dp)) {
            AmountLine(stringResource(R.string.sum_earned), rupees(s?.let { it.baseEarnedPaise - it.leaveDeductionPaise + it.offDayPayPaise } ?: r.earnedPaise))
            if (b.isVendor) {
                AmountLine(stringResource(R.string.sum_qty), ctx.qtyWithUnit(r.totalQtyMilli, b.person.unit ?: QtyUnit.LITRE))
            } else if (r.allowanceHalf > 0 || r.leaveUsedHalf > 0) {
                AmountLine(
                    stringResource(R.string.sum_leave),
                    halves(s?.leaveUsedHalf ?: r.leaveUsedHalf),
                    note = stringResource(R.string.sum_leave_value, halves(r.leaveFreeUsedHalf), halves(r.allowanceHalf), halves(s?.leaveCutHalf ?: r.leaveCutHalf)),
                )
            }
            val rec = s?.advanceRecoveredPaise ?: r.recoveryPaise
            if (rec != 0L) AmountLine(stringResource(R.string.sum_advance_rec), "−" + rupees(rec))
            val be = s?.let { it.bonusPaise + it.extrasPaise } ?: (r.bonusPaise + r.extrasPaise)
            if (be != 0L) AmountLine(stringResource(R.string.sum_bonus_extra), rupees(be))
            val carry = s?.carryInPaise ?: r.carryInPaise
            if (carry != 0L) AmountLine(stringResource(R.string.line_carry), rupees(carry))
            val paid = (s?.paidPaise ?: 0L) + (s?.priorPaymentsPaise ?: r.priorPaymentsPaise)
            if (paid != 0L) AmountLine(stringResource(R.string.sum_paid), rupees(paid))
            HorizontalDivider(Modifier.padding(vertical = 4.dp))
            val baaki = s?.carryOutPaise ?: r.payablePaise
            AmountLine(stringResource(R.string.sum_baaki), rupees(baaki), strong = true, color = if (baaki < 0) Khata.colors.absentInk else MaterialTheme.colorScheme.primary)
            val pending = s?.advancePendingPaise ?: r.advanceOutstandingAfterPaise
            if (pending > 0) AmountLine(stringResource(R.string.sum_advance_pending), rupees(pending))
            AnimatedVisibility(open) {
                Text(maths(ctx, b, r, month), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (!open) {
                Text(stringResource(R.string.expand_maths), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** One plain sentence on how earned pay was worked out. */
fun maths(ctx: android.content.Context, b: PersonBundle, r: com.kaamwalikhata.payroll.MonthResult, month: YearMonth): String {
    val rate = rupees(b.rateOn(month.atEndOfMonth()))
    val unit = b.person.unit ?: QtyUnit.LITRE
    return when (r.payType) {
        PayType.MONTHLY -> {
            val employed = r.days.count { it.resolved != Resolved.NOT_EMPLOYED }
            ctx.getString(R.string.maths_monthly, rupees(r.basePaise), employed.toString(), month.lengthOfMonth().toString())
        }
        PayType.DAILY -> ctx.getString(R.string.maths_daily, ctx.daysText(r.daysWorkedHalf), rate)
        PayType.PER_UNIT -> ctx.getString(R.string.maths_unit, ctx.qtyWithUnit(r.totalQtyMilli, unit), ctx.getString(R.string.per_unit_line, rate, ctx.getString(if (unit == QtyUnit.HALF_LITRE_PACKET) R.string.unit_litre else unit.labelRes())))
    }
}

/** Every pay change, newest first (phase 2 "salary revision history shown in UI"). Shown once there are two or more. */
@Composable
private fun RateHistory(b: PersonBundle) {
    val ctx = LocalContext.current
    val list = b.rates.sortedByDescending { it.effectiveFrom }
    if (list.size < 2) return
    val p = b.person
    KCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(R.string.rate_history), style = MaterialTheme.typography.titleMedium)
            list.forEachIndexed { i, r ->
                val amount = rupees(r.amountPaise)
                val value = when (p.payType) {
                    PayType.MONTHLY -> stringResource(R.string.per_month, amount)
                    PayType.DAILY -> stringResource(R.string.per_day, amount)
                    PayType.PER_UNIT -> stringResource(R.string.per_unit_line, amount, ctx.unitWord(1000, p.unit ?: QtyUnit.LITRE))
                }
                AmountLine(
                    stringResource(if (i == 0) R.string.rate_since_now else R.string.rate_since, ctx.longDate(r.effectiveFrom.toDate())),
                    value,
                    strong = i == 0,
                )
            }
        }
    }
}

@Composable
private fun Activity(b: PersonBundle, month: YearMonth, readOnly: Boolean) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    val items = b.money.filter { YearMonth.from(it.date.toDate()) == month }.sortedByDescending { it.date * 1_000_000_000_000L + it.createdAt % 1_000_000_000_000L }
    SectionTitle(stringResource(R.string.activity))
    if (items.isEmpty()) {
        Text(stringResource(R.string.no_activity), color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    KCard {
        Column(Modifier.padding(vertical = 4.dp)) {
            items.forEachIndexed { i, m ->
                if (i > 0) HorizontalDivider()
                Row(Modifier.padding(start = 16.dp, end = 4.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(moneyLabel(m.type)), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            ctx.shortDate(m.date.toDate()) + (m.note?.let { " · $it" } ?: ""),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        (if (m.type == MoneyType.ADVANCE || m.type == MoneyType.PAYMENT) "−" else "+") + rupees(m.amountPaise),
                        style = MaterialTheme.typography.titleMedium,
                    )
                    // Payments that belong to a settlement change only through reopening (R12).
                    if (!readOnly && m.settlementId == null && !b.isClosed(month)) {
                        IconButton(onClick = {
                            scope.launch {
                                val u = ctx.container.repo.deleteMoney(m.id)
                                undo?.show(ctx.getString(R.string.saved), u)
                            }
                        }) { Icon(Icons.Filled.Delete, stringResource(R.string.delete)) }
                    } else {
                        Spacer(Modifier.width(16.dp))
                    }
                }
            }
        }
    }
}
