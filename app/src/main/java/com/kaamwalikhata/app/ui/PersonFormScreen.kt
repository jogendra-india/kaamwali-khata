package com.kaamwalikhata.app.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Contacts
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SRole
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.PersonForm
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.app.data.toDate
import com.kaamwalikhata.payroll.PayType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

/** S4 Add or edit person. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PersonFormScreen(nav: Nav, personId: String?) {
    val ctx = LocalContext.current
    val c = ctx.container
    val snap by c.snapshot.collectAsStateWithLifecycle()
    val bundle = personId?.let { snap?.byId(it) }
    if (personId != null && bundle == null) return
    val p = bundle?.person
    val today = remember { LocalDate.now() }
    val scope = rememberCoroutineScope()

    var name by rememberSaveable { mutableStateOf(p?.name.orEmpty()) }
    var role by rememberSaveable { mutableStateOf(p?.role) }
    var payType by rememberSaveable { mutableStateOf(p?.payType ?: PayType.MONTHLY) }
    val oldAmount = bundle?.rateOn(today)
    var amount by rememberSaveable { mutableStateOf(oldAmount?.let { (it / 100).toString() }.orEmpty()) }
    var unit by rememberSaveable { mutableStateOf(p?.unit ?: QtyUnit.LITRE) }
    var qtyMilli by rememberSaveable { mutableIntStateOf(p?.defaultQtyMilli ?: 1000) }
    var offMask by rememberSaveable { mutableIntStateOf(p?.weeklyOffMask ?: 0) }
    var startDay by rememberSaveable { mutableStateOf(p?.startDate?.toLong() ?: today.toEpochDay()) }
    var phone by rememberSaveable { mutableStateOf(p?.phone.orEmpty()) }
    var upi by rememberSaveable { mutableStateOf(p?.upiId.orEmpty()) }
    var photo by rememberSaveable { mutableStateOf(p?.photoUri) }
    var more by rememberSaveable { mutableStateOf(false) }
    var leaveHalves by rememberSaveable { mutableIntStateOf(p?.paidLeaveHalfDays ?: 4) }
    var leaveTouched by rememberSaveable { mutableStateOf(p != null) }
    var cutLeave by rememberSaveable { mutableStateOf(p?.cutPayForExtraLeave ?: true) }
    var payOff by rememberSaveable { mutableStateOf(p?.payForOffDayWork ?: true) }
    var unmarked by rememberSaveable { mutableStateOf(p?.unmarkedCountsPresent ?: true) }
    var rateFromMonth by rememberSaveable { mutableStateOf(true) }
    var rateFromDay by rememberSaveable { mutableStateOf(today.toEpochDay()) }
    var tried by rememberSaveable { mutableStateOf(false) }
    var askLeft by remember { mutableStateOf(false) }
    var askDelete by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }

    val start = LocalDate.ofEpochDay(startDay)
    val paise = parseRupees(amount)
    val nameOk = name.trim().length in 1..40
    val amountOk = paise != null && paise in 100..10_00_000_00L
    val phoneDigits = normalisePhone(phone)
    val phoneOk = phone.isBlank() || phoneDigits != null
    val startOk = !start.isAfter(today.plusDays(30))
    val upiOk = upi.isBlank() || Upi.normalise(upi) != null
    val valid = nameOk && role != null && amountOk && phoneOk && startOk && upiOk
    val hasSettled = bundle?.settlements?.isNotEmpty() == true
    val amountChanged = bundle != null && paise != null && paise != oldAmount
    val firstOpen = bundle?.latestClosedMonth?.plusMonths(1)?.atDay(1)

    // Paid leave default: 2 days for monthly helpers, 0 for others, until the user changes it.
    val effectiveLeave = if (leaveTouched) leaveHalves else if (payType == PayType.MONTHLY && role?.isVendor == false) 4 else 0

    val contactPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        res.data?.data?.let { uri ->
            readContact(ctx, uri)?.let { (n, ph) ->
                if (name.isBlank()) name = n.take(40)
                normalisePhone(ph)?.let { phone = it }
            }
        }
    }
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { savePhoto(ctx, uri)?.let { photo = it } }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        TopAppBar(
            title = { Text(stringResource(if (p == null) R.string.add_person else R.string.edit_person)) },
            navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.cancel)) } },
        )
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(40) },
                    label = { Text(stringResource(R.string.field_name) + " *") },
                    singleLine = true,
                    isError = (tried || name.isNotEmpty()) && !nameOk,
                    supportingText = if ((tried || name.isNotEmpty()) && !nameOk) { { Text(stringResource(R.string.err_name)) } } else null,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        runCatching {
                            contactPicker.launch(Intent(Intent.ACTION_PICK, ContactsContract.CommonDataKinds.Phone.CONTENT_URI))
                        }
                    },
                    modifier = Modifier.heightIn(min = 56.dp),
                ) { Icon(Icons.Filled.Contacts, stringResource(R.string.pick_contact)) }
            }

            Text(stringResource(R.string.field_role) + " *", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Role.entries.forEach { r ->
                    FilterChip(
                        selected = role == r,
                        onClick = {
                            role = r
                            if (p == null) {
                                payType = r.defaultPayType
                                if (r == Role.WATER) unit = QtyUnit.CAN
                                if (r == Role.FLOWERS) unit = QtyUnit.PIECE
                                if (r == Role.MILK) unit = QtyUnit.LITRE
                            }
                        },
                        label = { Text(r.emoji + " " + stringResource(r.labelRes())) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            if (tried && role == null) Text(stringResource(R.string.required), color = MaterialTheme.colorScheme.error)

            Text(stringResource(R.string.field_pay_type), style = MaterialTheme.typography.titleSmall)
            val types = PayType.entries
            // Chips wrap to a second line on a small phone instead of breaking "Monthly salary" mid-word.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                types.forEach { t ->
                    FilterChip(
                        selected = payType == t,
                        onClick = { payType = t },
                        label = { Text(stringResource(t.labelRes())) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            val unitWord = stringResource(if (unit == QtyUnit.HALF_LITRE_PACKET) R.string.unit_litre else unit.labelRes())
            OutlinedTextField(
                value = amount,
                onValueChange = { amount = it.filter(Char::isDigit).take(7) },
                label = {
                    Text(
                        when (payType) {
                            PayType.MONTHLY -> stringResource(R.string.amount_monthly)
                            PayType.DAILY -> stringResource(R.string.amount_daily)
                            PayType.PER_UNIT -> stringResource(R.string.amount_per_unit, unitWord)
                        } + " *",
                    )
                },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall,
                isError = (tried || amount.isNotEmpty()) && !amountOk,
                supportingText = if ((tried || amount.isNotEmpty()) && !amountOk) { { Text(stringResource(R.string.err_amount)) } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            AnimatedVisibility(amountChanged) {
                Column {
                    Text(stringResource(R.string.rate_from_title), style = MaterialTheme.typography.titleSmall)
                    listOf(true, false).forEach { m ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(rateFromMonth == m, role = SRole.RadioButton) { rateFromMonth = m },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = rateFromMonth == m, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(if (m) R.string.rate_from_month else R.string.rate_from_date))
                        }
                    }
                    if (!rateFromMonth) {
                        DateField(stringResource(R.string.date), LocalDate.ofEpochDay(rateFromDay), today.plusDays(60), { rateFromDay = it.toEpochDay() }, min = firstOpen ?: start)
                    }
                    Text(stringResource(R.string.rate_from_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (payType == PayType.PER_UNIT) {
                Text(stringResource(R.string.field_unit), style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    QtyUnit.entries.forEach { u ->
                        FilterChip(selected = unit == u, onClick = { unit = u }, label = { Text(stringResource(u.labelRes())) }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
                Text(stringResource(R.string.field_default_qty), style = MaterialTheme.typography.titleSmall)
                val step = if (unit == QtyUnit.LITRE || unit == QtyUnit.KG) 250 else unit.stepMilli
                Row(verticalAlignment = Alignment.CenterVertically) {
                    QtyStepper(qtyMilli, step, { qtyMilli = it.coerceIn(step, 50_000) })
                    Spacer(Modifier.width(12.dp))
                    Text(ctx.unitWord(qtyMilli.toLong(), unit), maxLines = 1, softWrap = false, style = MaterialTheme.typography.bodyLarge)
                }
            }

            Text(stringResource(R.string.field_weekly_off), style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEach { d ->
                    val bit = 1 shl (d.value - 1)
                    FilterChip(
                        selected = offMask and bit != 0,
                        onClick = { offMask = offMask xor bit },
                        label = { Text(ctx.weekdayShort(d)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }

            if (!hasSettled) {
                DateField(stringResource(R.string.field_start), start, today.plusDays(30), { startDay = it.toEpochDay() })
                if (!startOk) Text(stringResource(R.string.err_start), color = MaterialTheme.colorScheme.error)
            }

            OutlinedTextField(
                value = phone,
                onValueChange = { phone = it.filter { ch -> ch.isDigit() || ch == '+' || ch == ' ' }.take(16) },
                label = { Text(stringResource(R.string.field_phone)) },
                singleLine = true,
                isError = !phoneOk,
                supportingText = if (!phoneOk) { { Text(stringResource(R.string.err_phone)) } } else null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = upi,
                onValueChange = { upi = it.filter { ch -> !ch.isWhitespace() }.take(80) },
                label = { Text(stringResource(R.string.field_upi)) },
                placeholder = { Text("name@okaxis") },
                singleLine = true,
                isError = !upiOk,
                supportingText = { Text(stringResource(if (upiOk) R.string.field_upi_help else R.string.err_upi)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
            )

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                    modifier = Modifier.heightIn(min = 56.dp),
                ) {
                    Icon(Icons.Filled.PhotoCamera, null)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.add_photo))
                }
                if (photo != null) {
                    TextButton(onClick = { photo = null }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.remove_photo)) }
                }
            }

            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(more, role = SRole.Button) { more = !more },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.more_settings), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                Icon(if (more) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
            }
            AnimatedVisibility(more) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (payType != PayType.PER_UNIT) {
                        Text(stringResource(R.string.field_paid_leave), style = MaterialTheme.typography.titleSmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            // Half steps: stored in half days, shown as days.
                            QtyStepper(effectiveLeave * 500, 500, { leaveHalves = (it / 500).coerceIn(0, 16); leaveTouched = true })
                            Spacer(Modifier.width(8.dp))
                            Text(ctx.daysText(effectiveLeave))
                        }
                        SwitchRow(stringResource(R.string.field_cut_leave), cutLeave) { cutLeave = it }
                        SwitchRow(stringResource(R.string.field_off_work), payOff) { payOff = it }
                    }
                    if (payType == PayType.DAILY) {
                        Text(stringResource(R.string.field_unmarked), style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(true, false).forEach { v ->
                                FilterChip(
                                    selected = unmarked == v,
                                    onClick = { unmarked = v },
                                    label = { Text(stringResource(if (v) R.string.unmarked_present else R.string.unmarked_not)) },
                                    modifier = Modifier.heightIn(min = 48.dp),
                                )
                            }
                        }
                    }
                }
            }

            if (bundle != null && !p!!.archived) {
                HorizontalDivider()
                OutlinedButton(onClick = { askLeft = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(R.string.helper_left))
                }
                TextButton(onClick = { askDelete = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Text(stringResource(if (hasSettled) R.string.archive else R.string.delete_person), color = MaterialTheme.colorScheme.error)
                }
            }
            Spacer(Modifier.height(8.dp))
        }
        // AC-4: Save stays off until the required fields are valid; each field says inline what is wrong.
        if (!valid) {
            Text(
                stringResource(R.string.save_needs),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
            )
        }
        Button(
            enabled = valid && !saving,
            onClick = {
                tried = true
                if (!valid || saving) return@Button
                saving = true
                val form = PersonForm(
                    name = name.trim(), role = role!!, payType = payType, amountPaise = paise!!,
                    unit = unit, defaultQtyMilli = qtyMilli, weeklyOffMask = offMask, startDate = start,
                    phone = phoneDigits, photoUri = photo, paidLeaveHalfDays = if (payType == PayType.PER_UNIT) 0 else effectiveLeave,
                    cutPayForExtraLeave = cutLeave, payForOffDayWork = payOff, unmarkedCountsPresent = unmarked,
                    upiId = Upi.normalise(upi),
                )
                scope.launch {
                    if (bundle == null) {
                        c.repo.addPerson(form)
                    } else {
                        val from = if (!amountChanged) null
                        else if (rateFromMonth) maxOf(YearMonth.from(today).atDay(1), firstOpen ?: start)
                        else LocalDate.ofEpochDay(rateFromDay)
                        c.repo.editPerson(bundle.id, form, from)
                    }
                    nav.back()
                }
            },
            modifier = Modifier.fillMaxWidth().padding(16.dp).navigationBarsPadding().heightIn(min = 56.dp),
        ) { Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium) }
    }

    if (askLeft && bundle != null) {
        LeftSheet(
            start = bundle.person.startDate.toDate(),
            today = today,
            onDismiss = { askLeft = false },
            onConfirm = { day ->
                askLeft = false
                scope.launch {
                    c.repo.setLeft(bundle.id, day)
                    nav.back()
                    nav.pay(bundle.id, YearMonth.from(day))
                }
            },
        )
    }
    if (askDelete && bundle != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text(stringResource(R.string.delete_title, bundle.person.name)) },
            text = { Text(stringResource(if (hasSettled) R.string.delete_blocked else R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    askDelete = false
                    scope.launch {
                        if (!c.repo.deletePerson(bundle.id)) {
                            c.repo.setLeft(bundle.id, bundle.person.endDate?.toDate() ?: today)
                            c.repo.archive(bundle.id)
                        }
                        nav.tab(Routes.TODAY)
                    }
                }) { Text(stringResource(if (hasSettled) R.string.archive else R.string.delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LeftSheet(start: LocalDate, today: LocalDate, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    var day by remember { mutableStateOf(maxOf(today, start)) }
    androidx.compose.material3.ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.helper_left_title), style = MaterialTheme.typography.titleLarge)
            DateField(stringResource(R.string.date), day, maxOf(today, start), { day = it }, min = start)
            Button(onClick = { onConfirm(day) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.helper_left_go))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, sub: String? = null, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(checked, role = SRole.Switch) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

/** Keeps a 10-digit Indian mobile number, dropping +91 or a leading 0. */
fun normalisePhone(raw: String): String? {
    var d = raw.filter(Char::isDigit)
    if (d.length == 12 && d.startsWith("91")) d = d.drop(2)
    if (d.length == 11 && d.startsWith("0")) d = d.drop(1)
    return if (d.length == 10 && d[0] in '6'..'9') d else null
}

private fun readContact(ctx: Context, uri: Uri): Pair<String, String>? = runCatching {
    ctx.contentResolver.query(
        uri,
        arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
        null, null, null,
    )?.use { cur -> if (cur.moveToFirst()) (cur.getString(0).orEmpty() to cur.getString(1).orEmpty()) else null }
}.getOrNull()

/** Copies the picked photo into app storage, scaled to 256 px. */
private suspend fun savePhoto(ctx: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
    runCatching {
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
        var sample = 1
        while (opts.outWidth / (sample * 2) >= 256 && opts.outHeight / (sample * 2) >= 256) sample *= 2
        val bmp = ctx.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching null
        val side = minOf(bmp.width, bmp.height)
        val square = Bitmap.createBitmap(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side)
        val scaled = Bitmap.createScaledBitmap(square, 256, 256, true)
        val dir = File(ctx.filesDir, "photos").apply { mkdirs() }
        val out = File(dir, UUID.randomUUID().toString() + ".jpg")
        FileOutputStream(out).use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        out.absolutePath
    }.getOrNull()
}
