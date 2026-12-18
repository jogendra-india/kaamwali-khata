package com.kaamwalikhata.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.PersonBundle
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.ui.theme.Khata
import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.MoneyType
import com.kaamwalikhata.payroll.PayType
import com.kaamwalikhata.payroll.Payroll
import com.kaamwalikhata.payroll.RecoveryMode
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * Shown inside a sheet when the month is already settled (R12): one tap reopens it
 * (and any later settled months), keeping the payment as a prior payment.
 */
@Composable
fun ReopenBanner(bundle: PersonBundle, month: YearMonth, onReopened: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val later = bundle.settlements.map { it.month }.filter { it > month.year * 100 + month.monthValue }.sorted()
    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.reopen_ask), style = MaterialTheme.typography.titleSmall)
            Text(stringResource(R.string.reopen_body), style = MaterialTheme.typography.bodySmall)
            if (later.isNotEmpty()) {
                val names = later.joinToString(", ") { ctx.monthYear(YearMonth.of(it / 100, it % 100)) }
                Text(stringResource(R.string.reopen_later, names), style = MaterialTheme.typography.bodySmall)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { scope.launch { ctx.container.repo.reopenFrom(bundle.id, month); onReopened() } },
                modifier = Modifier.heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.reopen)) }
        }
    }
}

private enum class DayChoice { AUTO, PRESENT, ABSENT, HALF, HOLIDAY, OFF, WORKED }

/** S6 Day sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DaySheet(bundle: PersonBundle, date: LocalDate, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val entry = bundle.dayEntry(date)
    val offDay = Payroll.isWeeklyOff(bundle.person.weeklyOffMask, date)
    val closed = bundle.isClosed(YearMonth.from(date))
    val step = (bundle.person.unit ?: QtyUnit.LITRE).stepMilli
    var choice by remember {
        mutableStateOf(
            when (entry?.status) {
                null -> if (offDay) DayChoice.OFF else DayChoice.AUTO
                DayStatus.PRESENT -> DayChoice.PRESENT
                DayStatus.ABSENT -> DayChoice.ABSENT
                DayStatus.HALF_DAY -> DayChoice.HALF
                DayStatus.PAID_HOLIDAY -> DayChoice.HOLIDAY
                DayStatus.OFF_DAY_WORKED -> DayChoice.WORKED
            },
        )
    }
    var qtyMilli by remember { mutableIntStateOf(bundle.resolve(date).qtyMilli) }
    var note by remember { mutableStateOf(entry?.note.orEmpty()) }
    var extra by remember { mutableStateOf(entry?.extraPaise?.takeIf { it > 0 }?.let { (it / 100).toString() }.orEmpty()) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.day_title, ctx.dayHeader(date), bundle.person.name), style = MaterialTheme.typography.titleLarge)
            if (closed) {
                ReopenBanner(bundle, YearMonth.from(date))
                return@Column
            }
            if (bundle.isVendor) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QtyStepper(qtyMilli, step, { qtyMilli = it; choice = DayChoice.PRESENT })
                    Spacer(Modifier.width(8.dp))
                    Text(ctx.unitWord(qtyMilli.toLong(), bundle.person.unit ?: QtyUnit.LITRE))
                }
                OutlinedButton(
                    onClick = { qtyMilli = 0; choice = DayChoice.ABSENT },
                    modifier = Modifier.heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.absent)) }
            } else {
                val c = Khata.colors
                val rows = if (offDay) {
                    listOf(DayChoice.OFF to (R.string.day_off_was to c.weeklyOff), DayChoice.WORKED to (R.string.day_worked to c.offWorked))
                } else {
                    listOf(
                        DayChoice.PRESENT to (R.string.present to c.present),
                        DayChoice.ABSENT to (R.string.absent to c.absent),
                        DayChoice.HALF to (R.string.half_day to c.halfDay),
                        DayChoice.HOLIDAY to (R.string.paid_holiday to c.paidHoliday),
                    )
                }
                rows.forEach { (value, pair) ->
                    val sel = choice == value || (value == DayChoice.PRESENT && choice == DayChoice.AUTO)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .selectable(sel, role = Role.RadioButton) { choice = value },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = sel, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        StatusDot(pair.second, size = 14.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(pair.first), style = MaterialTheme.typography.bodyLarge)
                        if (value == DayChoice.PRESENT && choice == DayChoice.AUTO) {
                            Text("  (" + stringResource(R.string.auto) + ")", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(100) },
                label = { Text(stringResource(R.string.day_note)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            if (!offDay || choice == DayChoice.WORKED || bundle.isVendor) {
                OutlinedTextField(
                    value = extra,
                    onValueChange = { extra = it.filter(Char::isDigit).take(6) },
                    label = { Text(stringResource(R.string.day_extra)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = {
                        scope.launch {
                            val u = ctx.container.repo.setDay(bundle.id, date, null)
                            undo?.show(ctx.getString(R.string.saved), u)
                            onDismiss()
                        }
                    },
                    modifier = Modifier.heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.day_reset)) }
                Spacer(Modifier.weight(1f))
                Button(
                    onClick = {
                        scope.launch {
                            val extraPaise = parseRupees(extra) ?: 0L
                            val status = when (choice) {
                                DayChoice.AUTO -> if (note.isNotBlank() || extraPaise > 0 || bundle.isVendor) DayStatus.PRESENT else null
                                DayChoice.PRESENT -> DayStatus.PRESENT
                                DayChoice.ABSENT -> DayStatus.ABSENT
                                DayChoice.HALF -> DayStatus.HALF_DAY
                                DayChoice.HOLIDAY -> DayStatus.PAID_HOLIDAY
                                DayChoice.OFF -> null
                                DayChoice.WORKED -> DayStatus.OFF_DAY_WORKED
                            }
                            val q = if (bundle.isVendor) (if (status == DayStatus.ABSENT) 0 else qtyMilli) else null
                            val u = ctx.container.repo.setDay(bundle.id, date, status, q, extraPaise, note)
                            undo?.show(ctx.getString(R.string.saved), u)
                            onDismiss()
                        }
                    },
                    modifier = Modifier.heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.done)) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Date picker limited to [max]; dates are handled in UTC as the picker expects. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(label: String, date: LocalDate, max: LocalDate, onPick: (LocalDate) -> Unit, min: LocalDate? = null) {
    val ctx = LocalContext.current
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
        Icon(Icons.Filled.CalendarMonth, null)
        Spacer(Modifier.width(8.dp))
        Text("$label: ${ctx.longDate(date)}")
    }
    if (open) {
        val maxMs = max.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
        val minMs = min?.atStartOfDay()?.toInstant(ZoneOffset.UTC)?.toEpochMilli() ?: Long.MIN_VALUE
        val picker = rememberDatePickerState(
            initialSelectedDateMillis = date.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in minMs..maxMs
                override fun isSelectableYear(year: Int) = year <= max.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                    }
                    open = false
                }) { Text(stringResource(R.string.done)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.cancel)) } },
        ) { DatePicker(picker) }
    }
}

/** S7 Money entry: Advance, Bonus or Extra work. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MoneySheet(bundle: PersonBundle, initial: MoneyType, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    val today = LocalDate.now()
    val types = listOf(MoneyType.ADVANCE, MoneyType.BONUS, MoneyType.EXTRA)
    var type by remember { mutableStateOf(initial) }
    var amount by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(today) }
    var note by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(RecoveryMode.FULL) }
    var instalment by remember { mutableStateOf("") }
    var instalmentEdited by remember { mutableStateOf(false) }
    var tried by remember { mutableStateOf(false) }

    val paise = parseRupees(amount)
    val limit = if (type == MoneyType.ADVANCE) 5_00_000_00L else 10_00_000_00L
    val amountOk = paise != null && paise in 100..limit
    val instPaise = parseRupees(instalment)
    val instOk = type != MoneyType.ADVANCE || mode == RecoveryMode.FULL ||
        (instPaise != null && instPaise >= 100 && paise != null && instPaise <= paise)
    val rate = bundle.rateOn(date)
    val monthPay = when (bundle.person.payType) {
        PayType.MONTHLY -> rate
        PayType.DAILY -> rate * 30
        PayType.PER_UNIT -> rate * (bundle.person.defaultQtyMilli ?: 1000) / 1000 * 30
    }
    val closed = bundle.isClosed(YearMonth.from(date))

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            TabRow(selectedTabIndex = types.indexOf(type)) {
                types.forEach { t ->
                    Tab(
                        selected = t == type,
                        onClick = { type = t },
                        modifier = Modifier.heightIn(min = 56.dp),
                        text = { Text(stringResource(moneyLabel(t))) },
                    )
                }
            }
            OutlinedTextField(
                value = amount,
                onValueChange = {
                    amount = it.filter(Char::isDigit).take(7)
                    if (!instalmentEdited) {
                        val p = parseRupees(amount)
                        // A third of the advance, rounded up to ₹100.
                        instalment = p?.let { v -> (((v / 100 + 2) / 3 + 99) / 100 * 100).toString() }.orEmpty()
                    }
                },
                label = { Text(stringResource(R.string.amount)) },
                textStyle = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                isError = tried && !amountOk,
                supportingText = if (tried && !amountOk) {
                    { Text(stringResource(if (type == MoneyType.ADVANCE) R.string.err_advance else R.string.err_amount)) }
                } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
            if (type == MoneyType.ADVANCE && paise != null && monthPay > 0 && paise > monthPay * 3) {
                Text(stringResource(R.string.warn_big_advance), color = Khata.colors.marigold, style = MaterialTheme.typography.bodyMedium)
            }
            DateField(stringResource(R.string.date), date, today, { date = it }, min = bundle.person.startDate.let { LocalDate.ofEpochDay(it.toLong()) })
            if (closed) ReopenBanner(bundle, YearMonth.from(date))
            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(100) },
                label = { Text(stringResource(R.string.note)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(R.string.chip_diwali, R.string.chip_rakhi, R.string.chip_medical, R.string.chip_school, R.string.chip_home).forEach { r ->
                    val label = stringResource(r)
                    FilterChip(selected = note == label, onClick = { note = label }, label = { Text(label) })
                }
            }
            if (type == MoneyType.ADVANCE) {
                listOf(RecoveryMode.FULL, RecoveryMode.INSTALMENT).forEach { m ->
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(mode == m, role = Role.RadioButton) { mode = m },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = mode == m, onClick = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (m == RecoveryMode.FULL) R.string.recover_full else R.string.recover_instalment))
                    }
                }
                if (mode == RecoveryMode.INSTALMENT) {
                    OutlinedTextField(
                        value = instalment,
                        onValueChange = { instalment = it.filter(Char::isDigit).take(7); instalmentEdited = true },
                        label = { Text(stringResource(R.string.instalment)) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        isError = tried && !instOk,
                        supportingText = if (tried && !instOk) { { Text(stringResource(R.string.err_instalment)) } } else null,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            }
            Button(
                onClick = {
                    tried = true
                    if (!amountOk || !instOk || closed || paise == null) return@Button
                    scope.launch {
                        val u = ctx.container.repo.addMoney(
                            bundle.id, type, paise, date, note,
                            recoveryMode = if (type == MoneyType.ADVANCE) mode else null,
                            instalmentPaise = if (type == MoneyType.ADVANCE && mode == RecoveryMode.INSTALMENT) instPaise else null,
                        )
                        undo?.show(ctx.getString(R.string.saved), u)
                        onDismiss()
                    }
                },
                enabled = !closed,
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.save)) }
            Spacer(Modifier.height(16.dp))
        }
    }
}

fun moneyLabel(t: MoneyType): Int = when (t) {
    MoneyType.ADVANCE -> R.string.money_advance
    MoneyType.BONUS -> R.string.money_bonus
    MoneyType.EXTRA -> R.string.money_extra
    MoneyType.PAYMENT -> R.string.money_payment
}
