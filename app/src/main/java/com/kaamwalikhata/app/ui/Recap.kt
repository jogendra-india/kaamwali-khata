package com.kaamwalikhata.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Settings
import com.kaamwalikhata.app.data.Snapshot
import com.kaamwalikhata.app.data.toInt
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * "Aapka mahina" recap: on the first open on or after the 1st, only when last month has a
 * settlement, dismissed in one tap (AC-30).
 */
@Composable
fun Recap(snap: Snapshot, settings: Settings, today: LocalDate) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val current = YearMonth.from(today)
    val prev = current.minusMonths(1)
    var dismissed by remember { mutableStateOf(false) }
    if (dismissed || settings.recapSeenMonth == current.toInt()) return
    val settled = snap.all.mapNotNull { b -> b.settlementFor(prev)?.let { b to it } }
    if (settled.isEmpty()) return

    val paid = settled.sumOf { it.second.paidPaise }
    val came = settled.filter { !it.first.isVendor }.map { it.first.person.name to it.second.daysWorkedHalf }
    // Milk counted in litres only (litre or half-litre packets), so the total reads in one unit.
    val milk = snap.all.filter { it.person.role == Role.MILK && (it.person.unit ?: QtyUnit.LITRE).let { u -> u == QtyUnit.LITRE || u == QtyUnit.HALF_LITRE_PACKET } }
    val milkNow = milk.sumOf { if (it.isEmployedOn(prev.atEndOfMonth()) || it.settlementFor(prev) != null) it.computeForSettlement(prev).totalQtyMilli else 0L }
    val before = prev.minusMonths(1)
    val milkBefore = milk.sumOf { b -> if (b.isEmployedOn(before.atEndOfMonth())) b.computeForSettlement(before).totalQtyMilli else 0L }
    val cards = buildList {
        add(0)
        if (came.isNotEmpty()) add(1)
        if (milkNow > 0) add(2)
    }
    var page by remember { mutableIntStateOf(0) }
    fun close() {
        dismissed = true
        scope.launch { ctx.container.settingsStore.setRecapSeen(current.toInt()) }
    }
    val people = pluralStringResource(R.plurals.people, settled.size, settled.size)
    AlertDialog(
        onDismissRequest = ::close,
        title = { Text(stringResource(R.string.recap_title) + " · " + ctx.monthYear(prev)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (cards[page]) {
                    0 -> {
                        Text("🪔", style = MaterialTheme.typography.displaySmall)
                        Text(stringResource(R.string.recap_paid, rupees(paid), ctx.monthLong(prev.monthValue)), style = MaterialTheme.typography.headlineSmall)
                        Text(stringResource(R.string.recap_people, people), style = MaterialTheme.typography.bodyLarge)
                    }
                    1 -> {
                        Text(stringResource(R.string.recap_attendance), style = MaterialTheme.typography.titleMedium)
                        came.take(6).forEach { (n, h) ->
                            Text("🌼 " + stringResource(R.string.recap_came, n, ctx.daysText(h)), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                    else -> {
                        Text("🥛", style = MaterialTheme.typography.displaySmall)
                        Text(stringResource(R.string.recap_milk, ctx.qtyWithUnit(milkNow, QtyUnit.LITRE)), style = MaterialTheme.typography.headlineSmall)
                        if (milkBefore > 0) {
                            val d = milkNow - milkBefore
                            Text(stringResource(R.string.recap_milk_change, (if (d >= 0) "+" else "−") + ctx.qtyWithUnit(kotlin.math.abs(d), QtyUnit.LITRE)))
                        }
                    }
                }
                OutlinedButton(
                    onClick = {
                        val lines = buildList {
                            came.forEach { (n, h) -> add(ctx.getString(R.string.recap_came, n, ctx.daysText(h))) }
                            if (milkNow > 0) add(ctx.getString(R.string.recap_milk, ctx.qtyWithUnit(milkNow, QtyUnit.LITRE)))
                        }
                        RecapCard.share(
                            ctx,
                            RecapCard.Content(
                                title = ctx.getString(R.string.recap_title) + " · " + ctx.monthYear(prev),
                                headline = rupees(paid),
                                sub = ctx.getString(R.string.recap_people, people),
                                lines = lines,
                                footer = ctx.getString(R.string.slip_footer),
                            ),
                            "recap-$prev",
                        )
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.recap_share)) }
                Spacer(Modifier.height(4.dp))
                Row { Text("${page + 1} / ${cards.size}", style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) }
            }
        },
        confirmButton = {
            if (page < cards.lastIndex) TextButton(onClick = { page++ }) { Text(stringResource(R.string.recap_next)) }
            else TextButton(onClick = ::close) { Text(stringResource(R.string.recap_close)) }
        },
        dismissButton = {
            if (page < cards.lastIndex) TextButton(onClick = ::close) { Text(stringResource(R.string.recap_close)) }
        },
    )
}
