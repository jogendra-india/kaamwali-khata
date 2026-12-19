package com.kaamwalikhata.app.ui

import android.app.TimePickerDialog
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.BuildConfig
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.crash.CrashLog
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.BackupData
import com.kaamwalikhata.app.data.BackupJson
import com.kaamwalikhata.app.data.toDate
import com.kaamwalikhata.app.notify.Reminders
import com.kaamwalikhata.app.ui.theme.Khata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** S11 Settings. */
@Composable
fun SettingsScreen(nav: Nav, onLanguage: (String) -> Unit, onLockTurnedOn: () -> Unit) {
    val ctx = LocalContext.current
    val c = ctx.container
    val settings by c.settings.collectAsStateWithLifecycle()
    val snap by c.snapshot.collectAsStateWithLifecycle()
    val s = settings ?: return
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    var name by remember(s.userName) { mutableStateOf(s.userName) }
    var household by remember(snap?.household?.name) { mutableStateOf(snap?.household?.name.orEmpty()) }
    var dialog by remember { mutableStateOf<String?>(null) }
    val canLock = remember {
        BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_WEAK or DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
    }
    fun reschedule() = Reminders.scheduleAll(ctx)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.tab_settings), style = MaterialTheme.typography.headlineSmall)

        SectionTitle(stringResource(R.string.set_language))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val current = s.lang.ifBlank { "en" }
            FilterChip(selected = current == "hi", onClick = { onLanguage("hi") }, label = { Text("हिन्दी") })
            FilterChip(selected = current == "en", onClick = { onLanguage("en") }, label = { Text("English") })
        }

        OutlinedTextField(
            value = name,
            onValueChange = { v -> name = v.take(40); scope.launch { c.settingsStore.setUserName(name) } },
            label = { Text(stringResource(R.string.set_your_name)) },
            supportingText = { Text(stringResource(R.string.optional)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        )
        OutlinedTextField(
            value = household,
            onValueChange = { v -> household = v.take(40); scope.launch { c.repo.setHouseholdName(household) } },
            label = { Text(stringResource(R.string.set_household)) },
            supportingText = { Text(stringResource(R.string.optional)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        snap?.let { HomesSection(it) }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        SwitchRow(stringResource(R.string.set_evening), s.eveningOn, sub = ctx.timeText(s.eveningMinutes)) { on ->
            scope.launch { c.settingsStore.setEvening(on, s.eveningMinutes); reschedule() }
        }
        if (s.eveningOn) {
            TextButton(onClick = {
                TimePickerDialog(ctx, { _, h, m ->
                    scope.launch { c.settingsStore.setEvening(true, h * 60 + m); reschedule() }
                }, s.eveningMinutes / 60, s.eveningMinutes % 60, false).show()
            }) { Text(stringResource(R.string.set_time) + ": " + ctx.timeText(s.eveningMinutes)) }
        }
        SwitchRow(stringResource(R.string.set_payday), s.paydayOn) { on ->
            scope.launch { c.settingsStore.setPayday(on, s.paydayDay); reschedule() }
        }
        if (s.paydayOn) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.set_payday_day), modifier = Modifier.weight(1f))
                QtyStepper(valueMilli = s.paydayDay * 1000, stepMilli = 1000, onChange = { v ->
                    val d = (v / 1000).coerceIn(1, 28)
                    scope.launch { c.settingsStore.setPayday(true, d); reschedule() }
                })
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        if (canLock) {
            SwitchRow(stringResource(R.string.set_lock), s.lockOn, sub = stringResource(R.string.set_lock_sub)) { on ->
                scope.launch {
                    c.settingsStore.setLock(on)
                    if (on) onLockTurnedOn()
                }
            }
        }
        SwitchRow(stringResource(R.string.set_chime), s.chimeOn) { on -> scope.launch { c.settingsStore.setChime(on) } }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        LinkRow(stringResource(R.string.set_past), onClick = nav::past)
        LinkRow(stringResource(R.string.set_backup), onClick = nav::backup)
        LinkRow(stringResource(R.string.set_help)) { dialog = "help" }
        LinkRow(stringResource(R.string.set_privacy)) { dialog = "privacy" }
        LinkRow(stringResource(R.string.set_crash)) { dialog = "crash" }
        LinkRow(stringResource(R.string.set_wipe), danger = true) { dialog = "wipe" }
        Text(
            stringResource(R.string.set_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 16.dp),
        )
    }

    when (dialog) {
        "help", "privacy" -> AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(stringResource(if (dialog == "help") R.string.set_help else R.string.set_privacy)) },
            text = { Text(stringResource(if (dialog == "help") R.string.help_body else R.string.privacy_body)) },
            confirmButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.done)) } },
        )
        "crash" -> {
            var count by remember { mutableStateOf(CrashLog.count(ctx)) }
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(stringResource(R.string.set_crash)) },
                text = {
                    Text(
                        if (count == 0) stringResource(R.string.crash_none)
                        else pluralStringResource(R.plurals.crash_count, count, count) + "\n\n" + stringResource(R.string.crash_body),
                    )
                },
                confirmButton = {
                    if (count > 0) TextButton(onClick = { CrashLog.share(ctx) }) { Text(stringResource(R.string.share)) }
                    else TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.done)) }
                },
                dismissButton = {
                    if (count > 0) TextButton(onClick = { CrashLog.clear(ctx); count = 0 }) { Text(stringResource(R.string.crash_clear)) }
                },
            )
        }
        "wipe" -> {
            var typed by remember { mutableStateOf("") }
            val word = stringResource(R.string.wipe_word)
            AlertDialog(
                onDismissRequest = { dialog = null },
                title = { Text(stringResource(R.string.wipe_title)) },
                text = {
                    Column {
                        Text(stringResource(R.string.wipe_body, word))
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(value = typed, onValueChange = { typed = it }, singleLine = true, label = { Text(word) })
                    }
                },
                confirmButton = {
                    TextButton(
                        // The Hindi word or the Latin MITAO both work, whatever keyboard is in use.
                        enabled = typed.trim().let { it.equals(word, ignoreCase = true) || it.equals("MITAO", ignoreCase = true) },
                        onClick = {
                            dialog = null
                            scope.launch {
                                c.repo.wipeAll()
                                undo?.show(ctx.getString(R.string.wipe_done))
                            }
                        },
                    ) { Text(stringResource(R.string.delete), color = Khata.colors.absentInk) }
                },
                dismissButton = { TextButton(onClick = { dialog = null }) { Text(stringResource(R.string.cancel)) } },
            )
        }
    }
}

@Composable
private fun LinkRow(label: String, danger: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = if (danger) Khata.colors.absentInk else MaterialTheme.colorScheme.onSurface,
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null)
    }
}

/** S12 Past helpers. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = ctx.container
    val snap by c.snapshot.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val past = snap?.past.orEmpty()
    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.past_title)) },
            navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close)) } },
        )
        if (past.isEmpty()) {
            Text(stringResource(R.string.past_empty), modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        LazyColumn(contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(sorted(past), key = { it.id }) { b ->
                val carry = b.settlements.maxByOrNull { it.month }?.carryOutPaise ?: 0L
                KCard(Modifier.clickable { nav.person(b.id) }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Avatar(b.person, 44.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(b.person.name, style = MaterialTheme.typography.titleMedium)
                            b.person.endDate?.let {
                                Text(stringResource(R.string.left_on, ctx.longDate(it.toDate())), style = MaterialTheme.typography.bodySmall)
                            }
                            if (carry != 0L) {
                                Surface(color = Khata.colors.marigold.copy(alpha = 0.25f), shape = MaterialTheme.shapes.small) {
                                    Text(stringResource(R.string.baaki_chip, rupees(carry)), style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
                                }
                            }
                        }
                        TextButton(onClick = { scope.launch { c.repo.restorePerson(b.id) } }) { Text(stringResource(R.string.restore)) }
                    }
                }
            }
        }
    }
}

/** S13 Backup and restore: one JSON file through the system file picker. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = ctx.container
    val settings by c.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    var pending by remember { mutableStateOf<BackupData?>(null) }
    var combine by remember { mutableStateOf<BackupData?>(null) }

    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val now = System.currentTimeMillis()
                    val json = BackupJson.encode(c.repo.exportData(), now)
                    ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                    c.settingsStore.setLastExport(now)
                }.isSuccess
            }
            if (ok) undo?.show(ctx.getString(R.string.export_done))
        }
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching {
                    val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                    BackupJson.decode(text)
                }.getOrNull()
            }
            if (data == null) undo?.show(ctx.getString(R.string.import_bad)) else pending = data
        }
    }

    val combiner = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val data = withContext(Dispatchers.IO) {
                runCatching {
                    val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                    BackupJson.decode(text)
                }.getOrNull()
            }
            if (data == null) undo?.show(ctx.getString(R.string.import_bad)) else combine = data
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(stringResource(R.string.backup_title)) },
            navigationIcon = { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.close)) } },
        )
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val last = settings?.lastExportAt ?: 0L
            Text(
                if (last > 0) stringResource(R.string.backup_last, ctx.longDate(Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate()))
                else stringResource(R.string.backup_never),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(stringResource(R.string.backup_android), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = { exporter.launch("kaamwali-khata-${java.time.LocalDate.now()}.json") },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.export)) }
            OutlinedButton(
                onClick = { importer.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.import_)) }

            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.family_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.family_body), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Button(
                onClick = { scope.launch { FamilyShare.send(ctx, c.repo.exportData()) } },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.family_send)) }
            OutlinedButton(
                onClick = { combiner.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
            ) { Text(stringResource(R.string.family_add)) }
        }
    }

    combine?.let { data ->
        val people = pluralStringResource(R.plurals.people, data.persons.count { it.deletedAt == null }, data.persons.count { it.deletedAt == null })
        AlertDialog(
            onDismissRequest = { combine = null },
            title = { Text(stringResource(R.string.family_add)) },
            text = { Text(stringResource(R.string.family_confirm, people)) },
            confirmButton = {
                TextButton(onClick = {
                    combine = null
                    scope.launch {
                        val n = c.repo.mergeData(data)
                        Reminders.scheduleAll(ctx)
                        undo?.show(if (n == 0) ctx.getString(R.string.family_nothing_new) else ctx.resources.getQuantityString(R.plurals.family_done, n, n))
                    }
                }) { Text(stringResource(R.string.family_combine)) }
            },
            dismissButton = { TextButton(onClick = { combine = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }

    pending?.let { data ->
        val dates = data.days.map { it.date } + data.persons.map { it.startDate }
        val from = dates.minOrNull()?.let { ctx.longDate(it.toDate()) } ?: "–"
        val to = dates.maxOrNull()?.let { ctx.longDate(it.toDate()) } ?: "–"
        val people = pluralStringResource(R.plurals.people, data.persons.size, data.persons.size)
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.import_title)) },
            text = { Text(stringResource(R.string.import_body, people, from, to)) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    scope.launch {
                        c.repo.importData(data)
                        Reminders.scheduleAll(ctx)
                        undo?.show(ctx.getString(R.string.import_done))
                    }
                }) { Text(stringResource(R.string.import_replace)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

