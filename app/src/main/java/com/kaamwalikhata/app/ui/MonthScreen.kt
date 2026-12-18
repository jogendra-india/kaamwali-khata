package com.kaamwalikhata.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.PersonBundle
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Snapshot
import com.kaamwalikhata.app.data.toMonth
import com.kaamwalikhata.app.ui.theme.Khata
import java.time.LocalDate
import java.time.YearMonth

/** BAAKI: still to pay. OWES: not settled, and their advance is more than the pay (nothing is due to them). */
enum class RowStatus { BAAKI, OWES, POORA, AAGE }

data class MonthRow(val b: PersonBundle, val amountPaise: Long, val status: RowStatus, val qtyMilli: Long) {
    /** The amount beside the status: what they owe is shown as a plain amount next to "Owes you". */
    val shownPaise: Long get() = if (status == RowStatus.OWES) -amountPaise else amountPaise
}

/** One row per person who worked in [month] or has a settlement for it. */
fun monthRows(snap: Snapshot, month: YearMonth, today: LocalDate): List<MonthRow> =
    sorted(snap.all).mapNotNull { b ->
        val s = b.settlementFor(month)
        val r = if (s != null) b.computeForSettlement(month) else b.computeLive(month, today)
        if (s == null && (!r.employed || b.person.archived && !b.hasLeft)) return@mapNotNull null
        if (s == null && b.isClosed(month)) return@mapNotNull null
        when {
            s != null -> MonthRow(b, s.paidPaise, if (s.carryOutPaise == 0L) RowStatus.POORA else RowStatus.AAGE, r.totalQtyMilli)
            else -> MonthRow(b, r.payablePaise, if (r.payablePaise < 0) RowStatus.OWES else RowStatus.BAAKI, r.totalQtyMilli)
        }
    }

/** S10 Hisaab (Month tab). */
@Composable
fun MonthScreen(nav: Nav) {
    val ctx = LocalContext.current
    val snap by ctx.container.snapshot.collectAsStateWithLifecycle()
    val s = snap ?: return
    val today = remember { LocalDate.now() }
    val current = YearMonth.from(today)
    var monthInt by rememberSaveable { mutableStateOf(current.year * 100 + current.monthValue) }
    val month = monthInt.toMonth()
    val rows = remember(s, month) { monthRows(s, month, today) }
    val totals = monthTotals(rows)
    val paid = totals.paidPaise
    val pending = totals.pendingPaise
    val total = totals.totalPaise
    val lastDay = minOf(today, month.atEndOfMonth())
    val fullMonth = month.isBefore(current) && recordedInMonth(s, month, today) == month.lengthOfMonth()
    val helpers = rows.filter { !it.b.isVendor }
    val vendors = rows.filter { it.b.isVendor }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Switcher(
                label = ctx.monthYear(month),
                onPrev = { monthInt = month.minusMonths(1).let { it.year * 100 + it.monthValue } },
                onNext = { monthInt = month.plusMonths(1).let { it.year * 100 + it.monthValue } },
                nextEnabled = month.isBefore(current),
                prevDesc = stringResource(R.string.prev_month),
                nextDesc = stringResource(R.string.next_month),
                trailing = {
                    if (fullMonth) {
                        Surface(color = Khata.colors.marigold, shape = RoundedCornerShape(50)) {
                            Text(
                                "🏅 " + stringResource(R.string.full_month_badge),
                                style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                },
            )
        }
        item {
            KCard {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.month_total, rupees(total)), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    PaidBar(paid, total)
                    Spacer(Modifier.height(8.dp))
                    Row {
                        StatusDot(Khata.colors.present)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.month_paid, rupees(paid)), style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.width(16.dp))
                        StatusDot(Khata.colors.marigold)
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.month_pending, rupees(pending)), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
        if (rows.isEmpty()) {
            item { Text(stringResource(R.string.empty_month), modifier = Modifier.padding(vertical = 24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant) }
        } else if (rows.none { it.status == RowStatus.BAAKI || it.status == RowStatus.OWES }) {
            item { Text("🎉 " + stringResource(R.string.all_settled), color = Khata.colors.present) }
        }
        items(helpers, key = { it.b.id }) { row -> PersonRow(row) { nav.person(row.b.id, month) } }
        if (vendors.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.vendors_group)) }
            items(vendors, key = { it.b.id }) { row -> PersonRow(row) { nav.person(row.b.id, month) } }
        }
        if (rows.isNotEmpty()) {
            item {
                OutlinedButton(
                    onClick = { shareText(ctx, monthSummary(ctx, month, rows, total)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 8.dp),
                ) { Text(stringResource(R.string.share_all)) }
            }
        }
        item { Spacer(Modifier.height(if (lastDay == today) 24.dp else 8.dp)) }
    }
}

@Composable
private fun PaidBar(paid: Long, total: Long) {
    val frac = if (total <= 0) 0f else (paid.toFloat() / total).coerceIn(0f, 1f)
    Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(6.dp)).background(Khata.colors.marigold.copy(alpha = 0.35f))) {
        if (frac > 0f) Box(Modifier.fillMaxHeight().weight(frac).background(Khata.colors.present))
        if (frac < 1f) Spacer(Modifier.weight(1f - frac))
    }
}

@Composable
private fun PersonRow(row: MonthRow, onClick: () -> Unit) {
    val ctx = LocalContext.current
    val (label, color) = when (row.status) {
        RowStatus.BAAKI -> stringResource(R.string.status_baaki) to Khata.colors.marigold
        RowStatus.OWES -> stringResource(R.string.status_owes) to Khata.colors.absent
        RowStatus.POORA -> stringResource(R.string.status_poora) to Khata.colors.present
        RowStatus.AAGE -> stringResource(R.string.status_aage) to Khata.colors.teal
    }
    KCard(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.padding(12.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Avatar(row.b.person, 44.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(row.b.person.name, style = MaterialTheme.typography.titleMedium)
                if (row.b.isVendor) {
                    val unit = row.b.person.unit ?: QtyUnit.LITRE
                    Text(ctx.qtyWithUnit(row.qtyMilli, unit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(rupees(row.shownPaise), style = MaterialTheme.typography.titleMedium)
                Surface(color = color.copy(alpha = 0.18f), shape = RoundedCornerShape(50)) {
                    Text(label, color = if (row.status == RowStatus.BAAKI || row.status == RowStatus.OWES) MaterialTheme.colorScheme.onSurface else color, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp))
                }
            }
        }
    }
}

internal fun monthSummary(ctx: android.content.Context, month: YearMonth, rows: List<MonthRow>, total: Long): String {
    val sb = StringBuilder()
    sb.append("*").append(ctx.monthYear(month)).append("*\n")
    rows.forEach { r ->
        val st = ctx.getString(
            when (r.status) {
                RowStatus.BAAKI -> R.string.status_baaki
                RowStatus.OWES -> R.string.status_owes
                RowStatus.POORA -> R.string.status_poora
                RowStatus.AAGE -> R.string.status_aage
            },
        )
        sb.append(r.b.person.name).append(": ").append(rupees(r.shownPaise)).append(" (").append(st).append(")\n")
    }
    sb.append('\n').append(ctx.getString(R.string.month_total, rupees(total)))
    sb.append("\n\n_").append(ctx.getString(R.string.slip_footer)).append("_")
    return sb.toString()
}

