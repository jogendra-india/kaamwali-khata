package com.kaamwalikhata.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.PersonBundle
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Settings
import com.kaamwalikhata.app.data.Snapshot
import com.kaamwalikhata.app.ui.theme.Khata
import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.Payroll
import com.kaamwalikhata.payroll.Resolved
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** S3 Aaj, with S2 as its empty state. */
@Composable
fun TodayScreen(nav: Nav) {
    val ctx = LocalContext.current
    val c = ctx.container
    val snapState by c.snapshot.collectAsStateWithLifecycle()
    val settingsState by c.settings.collectAsStateWithLifecycle()
    val snap = snapState ?: return
    val settings = settingsState ?: return
    val today = remember { LocalDate.now() }
    if (snap.all.isEmpty()) {
        Welcome(snap, onAdd = nav::addPerson)
        return
    }
    var dateDay by rememberSaveable { mutableLongStateOf(today.toEpochDay()) }
    val date = LocalDate.ofEpochDay(dateDay)
    var reorder by rememberSaveable { mutableStateOf(false) }
    var sheetFor by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    val heavy = thump()

    val people = sorted(snap.onDate(date))
    val month = YearMonth.from(date)
    val anyAuto = people.any { it.isScheduled(date) && it.dayEntry(date) == null }
    val recorded = recordedInMonth(snap, month, today)
    val streakDays = streak(snap, today)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Column(Modifier.statusBarsPadding()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(greeting(settings), style = MaterialTheme.typography.headlineSmall)
                            if (streakDays >= 2) {
                                Text(
                                    "🔥 " + stringResource(R.string.streak, streakDays),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Khata.colors.warnInk,
                                )
                            }
                        }
                        MonthRing(recorded, month.lengthOfMonth())
                    }
                    if (snap.homes.size >= 2) HomeChips(snap, Modifier.padding(top = 4.dp))
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Switcher(
                            label = ctx.dayHeader(date),
                            onPrev = { dateDay -= 1 },
                            onNext = { dateDay += 1 },
                            nextEnabled = date.isBefore(today),
                            prevDesc = stringResource(R.string.prev_day),
                            nextDesc = stringResource(R.string.next_day),
                            modifier = Modifier.weight(1f),
                        )
                        if (date != today) {
                            AssistChip(onClick = { dateDay = today.toEpochDay() }, label = { Text(stringResource(R.string.today_chip)) })
                        }
                        IconButton(onClick = { reorder = !reorder }) {
                            Icon(Icons.Filled.SwapVert, stringResource(R.string.reorder))
                        }
                    }
                }
            }
            item(key = "banners") {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    NotificationAsk(settings, snap)
                    Coach(settings)
                }
            }
            item(key = "allcame") {
                when {
                    anyAuto -> Button(
                        onClick = {
                            heavy()
                            scope.launch {
                                val u = c.repo.confirmAll(date)
                                undo?.show(ctx.getString(R.string.marked_all), u)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text(stringResource(R.string.all_came_button), style = MaterialTheme.typography.titleMedium) }
                    people.isNotEmpty() && dayRecorded(snap, date) -> Surface(
                        color = Khata.colors.present.copy(alpha = 0.15f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            stringResource(R.string.day_done),
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.titleMedium,
                            color = Khata.colors.presentInk,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
            if (people.isEmpty()) {
                item(key = "nobody") {
                    Text(stringResource(R.string.nobody_today), modifier = Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(people, key = { it.id }) { b ->
                Box(Modifier.animateItem()) {
                    PersonCard(
                        b = b,
                        date = date,
                        reorder = reorder,
                        onOpen = { nav.person(b.id, month) },
                        onLong = { sheetFor = b.id },
                        onMove = { dir ->
                            val ids = people.map { it.id }.toMutableList()
                            val i = ids.indexOf(b.id)
                            val j = (i + dir).coerceIn(0, ids.lastIndex)
                            if (i != j) {
                                ids.removeAt(i); ids.add(j, b.id)
                                // Keep people not shown today after the reordered ones.
                                val rest = sorted(snap.active).map { it.id }.filter { it !in ids }
                                scope.launch { c.repo.moveTo(ids + rest) }
                            }
                        },
                    )
                }
            }
            item(key = "footer") {
                KCard(Modifier.clickable { nav.tab(Routes.MONTH) }) {
                    Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.month_so_far, rupees(monthSoFar(snap, month, today))),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text("›", style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = nav::addPerson,
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text(stringResource(R.string.add_fab)) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        )
    }
    sheetFor?.let { id ->
        snap.byId(id)?.let { DaySheet(it, date) { sheetFor = null } } ?: run { sheetFor = null }
    }
    Recap(snap, settings, today)
}

@Composable
private fun greeting(s: Settings): String {
    val h = LocalTime.now().hour
    val g = stringResource(
        when {
            h < 12 -> R.string.greet_morning
            h < 17 -> R.string.greet_afternoon
            else -> R.string.greet_evening
        },
    )
    return if (s.userName.isBlank()) g else stringResource(R.string.greet_named, g, s.userName)
}

@Composable
private fun Welcome(snap: Snapshot, onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (snap.homes.size >= 2) {
            HomeChips(snap)
            Spacer(Modifier.height(16.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("🧹", "🍳", "🚗", "🥛").forEach {
                Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.secondaryContainer) {
                    Text(it, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(12.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("🏠", style = MaterialTheme.typography.displayLarge)
        Spacer(Modifier.height(24.dp))
        Text(stringResource(R.string.welcome_title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(R.string.welcome_body),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(32.dp))
        Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Icon(Icons.Filled.Add, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.welcome_cta), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PersonCard(
    b: PersonBundle,
    date: LocalDate,
    reorder: Boolean,
    onOpen: () -> Unit,
    onLong: () -> Unit,
    onMove: (Int) -> Unit,
) {
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    val undo = LocalUndo.current
    val tap = tick()
    val info = b.resolve(date)
    val closed = b.isClosed(YearMonth.from(date))
    val k = Khata.colors
    val offDay = Payroll.isWeeklyOff(b.person.weeklyOffMask, date)
    val tint = when (info.resolved) {
        Resolved.ABSENT -> k.absent
        Resolved.HALF_DAY -> k.halfDay
        Resolved.PAID_HOLIDAY -> k.paidHoliday
        Resolved.OFF -> k.weeklyOff
        Resolved.OFF_WORKED -> k.offWorked
        Resolved.PRESENT, Resolved.PRESENT_AUTO -> k.present
        else -> Color.Transparent
    }
    val bg by animateColorAsState(
        if (tint == Color.Transparent) MaterialTheme.colorScheme.surface
        else androidx.compose.ui.graphics.lerp(MaterialTheme.colorScheme.surface, tint, if (info.resolved == Resolved.PRESENT_AUTO) 0.04f else 0.10f),
        label = "cardTint",
    )

    fun write(status: DayStatus?, qty: Int? = null, message: Int) {
        if (closed) { onOpen(); return }
        scope.launch {
            val u = c.repo.setDay(b.id, date, status, qty)
            undo?.show(ctx.getString(message, b.person.name), u)
        }
    }

    KCard(Modifier.combinedClickable(onClick = onOpen, onLongClick = onLong), color = bg) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(b.person)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(b.person.name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
                    Text(
                        b.person.role.emoji + " " + stringResource(b.person.role.labelRes()),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (reorder) {
                    IconButton(onClick = { onMove(-1) }) { Icon(Icons.Filled.KeyboardArrowUp, stringResource(R.string.move_up)) }
                    IconButton(onClick = { onMove(1) }) { Icon(Icons.Filled.KeyboardArrowDown, stringResource(R.string.move_down)) }
                } else if (info.resolved == Resolved.PAID_HOLIDAY) {
                    Text(stringResource(R.string.paid_holiday), color = k.paidHoliday, style = MaterialTheme.typography.labelLarge)
                }
            }
            when {
                reorder -> Unit
                b.isVendor -> {
                    val unit = b.person.unit ?: QtyUnit.LITRE
                    // Stepper and unit on one line, "Didn't come" under it, so nothing is squeezed on a small phone.
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            QtyStepper(
                                valueMilli = info.qtyMilli,
                                stepMilli = unit.stepMilli,
                                onChange = { q -> write(if (q == 0) DayStatus.ABSENT else DayStatus.PRESENT, q, R.string.saved) },
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(ctx.unitWord(info.qtyMilli.toLong(), unit), maxLines = 1, softWrap = false, style = MaterialTheme.typography.bodyLarge)
                        }
                        OutlinedButton(
                            onClick = { tap(); write(DayStatus.ABSENT, 0, R.string.marked_absent) },
                            modifier = Modifier.padding(top = 8.dp).heightIn(min = 56.dp),
                        ) { Text(stringResource(R.string.absent)) }
                    }
                }
                offDay && info.resolved != Resolved.OFF_WORKED -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.off_today, ctx.weekdayLong(date.dayOfWeek)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = { tap(); write(DayStatus.OFF_DAY_WORKED, message = R.string.marked_present) },
                        modifier = Modifier.heightIn(min = 56.dp),
                    ) { Text(stringResource(R.string.came_today_link)) }
                }
                info.resolved == Resolved.OFF_WORKED -> Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusDot(k.offWorked, size = 14.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.worked_off_day), modifier = Modifier.weight(1f))
                    TextButton(onClick = { write(null, message = R.string.saved) }, modifier = Modifier.heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.day_off_was))
                    }
                }
                else -> {
                    val sel = when (info.resolved) {
                        Resolved.PRESENT, Resolved.PRESENT_AUTO -> Mark.PRESENT
                        Resolved.ABSENT -> Mark.ABSENT
                        Resolved.HALF_DAY -> Mark.HALF
                        else -> null
                    }
                    AttendanceToggle(
                        selected = sel,
                        auto = info.resolved == Resolved.PRESENT_AUTO,
                        onSelect = { m ->
                            if (m == sel && info.explicit) return@AttendanceToggle
                            when (m) {
                                Mark.PRESENT -> write(DayStatus.PRESENT, message = R.string.marked_present)
                                Mark.ABSENT -> write(DayStatus.ABSENT, message = R.string.marked_absent)
                                Mark.HALF -> write(DayStatus.HALF_DAY, message = R.string.marked_half)
                            }
                        },
                    )
                }
            }
        }
    }
}

/** Reason sheet for POST_NOTIFICATIONS after the first person, then a weekly banner if denied. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationAsk(settings: Settings, snap: Snapshot) {
    if (Build.VERSION.SDK_INT < 33 || snap.active.isEmpty()) return
    val ctx = LocalContext.current
    val c = ctx.container
    val scope = rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        granted = ok
        if (ok) com.kaamwalikhata.app.notify.Reminders.scheduleAll(ctx)
    }
    if (granted) return
    if (!settings.notifAsked) {
        ModalBottomSheet(onDismissRequest = { scope.launch { c.settingsStore.setNotifAsked(); c.settingsStore.setNotifBanner(System.currentTimeMillis()) } }) {
            Column(Modifier.padding(24.dp).navigationBarsPadding(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("🔔", style = MaterialTheme.typography.displaySmall)
                Text(stringResource(R.string.notif_reason_title), style = MaterialTheme.typography.titleLarge)
                Text(stringResource(R.string.notif_reason_body), style = MaterialTheme.typography.bodyLarge)
                Button(
                    onClick = {
                        scope.launch { c.settingsStore.setNotifAsked(); c.settingsStore.setNotifBanner(System.currentTimeMillis()) }
                        launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.notif_reason_ok)) }
                TextButton(
                    onClick = { scope.launch { c.settingsStore.setNotifAsked(); c.settingsStore.setNotifBanner(System.currentTimeMillis()) } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.notif_reason_later)) }
                Spacer(Modifier.height(8.dp))
            }
        }
        return
    }
    val week = 7L * 24 * 60 * 60 * 1000
    var show by remember { mutableStateOf(System.currentTimeMillis() - settings.notifBannerAt > week) }
    LaunchedEffect(show) { if (show) c.settingsStore.setNotifBanner(System.currentTimeMillis()) }
    AnimatedVisibility(show) {
        Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.small) {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.notif_banner), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = { show = false; launcher.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    Text(stringResource(R.string.notif_banner_action))
                }
            }
        }
    }
}

/** Three-step coach mark shown once after the first person is added. */
@Composable
private fun Coach(settings: Settings) {
    if (settings.coachDone) return
    val c = LocalContext.current.container
    val scope = rememberCoroutineScope()
    var step by rememberSaveable { mutableIntStateOf(0) }
    val texts = listOf(R.string.coach_1, R.string.coach_2, R.string.coach_3)
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
        Column(Modifier.padding(16.dp)) {
            Text("${step + 1}/3", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(stringResource(texts[step]), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(
                    onClick = { if (step < 2) step++ else scope.launch { c.settingsStore.setCoachDone() } },
                    modifier = Modifier.heightIn(min = 56.dp),
                ) { Text(stringResource(if (step < 2) R.string.coach_next else R.string.coach_done)) }
            }
        }
    }
}
