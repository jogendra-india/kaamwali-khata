package com.kaamwalikhata.app.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.kaamwalikhata.app.MainActivity
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.Snapshot
import com.kaamwalikhata.app.ui.rupees
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale
import java.util.concurrent.TimeUnit

/** Local reminders only (spec 2.9): evening check and pay day. At most two on any day. */
object Reminders {
    const val CH_DAILY = "rozana_yaad"
    const val CH_PAYDAY = "salary_ka_din"
    const val ID_EVENING = 1001
    const val ID_PAYDAY = 1002
    const val EXTRA_OPEN = "open"
    const val OPEN_TODAY = "today"
    const val OPEN_MONTH = "month"
    const val OPEN_BACKUP = "backup"
    private const val WORK_EVENING = "evening"
    private const val WORK_PAYDAY = "payday"
    private const val PAYDAY_MINUTES = 10 * 60
    private const val REPEAT_AFTER_DAYS = 3L

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val c = localized(context)
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_DAILY, c.getString(R.string.ch_daily), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_PAYDAY, c.getString(R.string.ch_payday), NotificationManager.IMPORTANCE_DEFAULT))
    }

    /** Re-plans both reminders from the current settings. Safe to call often. */
    fun scheduleAll(context: Context) {
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                planAll(app)
            } catch (e: Exception) {
                // A reminder that can't be planned must never take the app down.
                android.util.Log.w("Reminders", "Could not plan reminders", e)
            }
        }
    }

    private suspend fun planAll(app: Context) {
        run {
            val s = app.container.settingsStore.get()
            val wm = WorkManager.getInstance(app)
            val now = LocalDateTime.now()
            if (s.eveningOn) {
                val delay = delayUntil(now, nextEvening(now, s.eveningMinutes))
                wm.enqueueUniqueWork(
                    WORK_EVENING, ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<EveningWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
                )
            } else {
                wm.cancelUniqueWork(WORK_EVENING)
            }
            if (s.paydayOn) {
                val delay = delayUntil(now, nextPayday(now, s.paydayDay))
                wm.enqueueUniqueWork(
                    WORK_PAYDAY, ExistingWorkPolicy.REPLACE,
                    OneTimeWorkRequestBuilder<PaydayWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build(),
                )
            } else {
                wm.cancelUniqueWork(WORK_PAYDAY)
            }
        }
    }

    fun nextEvening(now: LocalDateTime, minutes: Int): LocalDateTime {
        val today = now.toLocalDate().atTime(LocalTime.of(minutes / 60, minutes % 60))
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /** The next pay-day slot: the chosen day at 10 AM, or the gentle repeat three days later. */
    fun nextPayday(now: LocalDateTime, day: Int): LocalDateTime {
        val time = LocalTime.of(PAYDAY_MINUTES / 60, 0)
        var ym = YearMonth.from(now)
        repeat(3) {
            val first = ym.atDay(day.coerceIn(1, ym.lengthOfMonth())).atTime(time)
            val repeatAt = first.plusDays(REPEAT_AFTER_DAYS)
            if (first.isAfter(now)) return first
            if (repeatAt.isAfter(now)) return repeatAt
            ym = ym.plusMonths(1)
        }
        return now.plusDays(1)
    }

    private fun delayUntil(now: LocalDateTime, at: LocalDateTime): Long =
        Duration.between(now, at).toMillis().coerceAtLeast(60_000)

    /** A context in the app's chosen language, for text built outside an activity. */
    fun localized(context: Context): Context {
        val lang = runCatching {
            kotlinx.coroutines.runBlocking { context.container.settingsStore.get().lang }
        }.getOrDefault("")
        return withLanguage(context, lang)
    }

    fun withLanguage(context: Context, lang: String): Context {
        if (lang.isBlank()) return context
        val config = Configuration(context.resources.configuration)
        config.setLocale(Locale.forLanguageTag(lang))
        return context.createConfigurationContext(config)
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun openApp(context: Context, where: String, code: Int): PendingIntent {
        val i = Intent(context, MainActivity::class.java)
            .putExtra(EXTRA_OPEN, where)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** People scheduled today whose day is still automatic (spec 2.9 evening rule). */
    fun autoToday(snap: Snapshot, today: LocalDate) =
        snap.onDate(today).filter { it.isScheduled(today) && it.dayEntry(today) == null }

    /** "Neha, Raju and Milk"; past three names, "Neha, Raju, Milk and 2 more", so nobody is silently left out. */
    fun names(c: Context, list: List<String>): String {
        if (list.size > 3) {
            val rest = list.size - 3
            return list.take(3).joinToString(", ") + " " + c.getString(R.string.and_word) + " " +
                c.resources.getQuantityString(R.plurals.and_more, rest, rest)
        }
        return when (list.size) {
            0 -> ""
            1 -> list[0]
            else -> list.dropLast(1).joinToString(", ") + " " + c.getString(R.string.and_word) + " " + list.last()
        }
    }
}

class EveningWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        try {
            val s = app.container.settingsStore.get()
            if (!s.eveningOn || !Reminders.canNotify(app)) return Result.success()
            val today = LocalDate.now()
            val snap = app.container.repo.current()
            val auto = Reminders.autoToday(snap, today)
            if (auto.isEmpty()) return Result.success()
            val c = Reminders.withLanguage(app, s.lang)
            val yes = PendingIntent.getBroadcast(
                app, 11, Intent(app, AllCameReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val n = NotificationCompat.Builder(app, Reminders.CH_DAILY)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(R.string.n_evening_title))
                .setContentText(Reminders.names(c, auto.map { it.person.name }))
                .setContentIntent(Reminders.openApp(app, Reminders.OPEN_TODAY, 12))
                .addAction(0, c.getString(R.string.n_all_came), yes)
                .addAction(0, c.getString(R.string.n_change), Reminders.openApp(app, Reminders.OPEN_TODAY, 13))
                .setAutoCancel(true)
                .build()
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(app).notify(Reminders.ID_EVENING, n)
            return Result.success()
        } finally {
            Reminders.scheduleAll(app)
        }
    }
}

class PaydayWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        try {
            val s = app.container.settingsStore.get()
            if (!s.paydayOn || !Reminders.canNotify(app)) return Result.success()
            val today = LocalDate.now()
            val last = YearMonth.from(today).minusMonths(1)
            val snap = app.container.repo.current()
            val due = snap.all.filter { b ->
                !b.isClosed(last) && b.compute(last, last.atEndOfMonth()).employed
            }
            if (due.isEmpty()) return Result.success()
            val total = due.sumOf { it.computeForSettlement(last).payablePaise.coerceAtLeast(0) }
            val c = Reminders.withLanguage(app, s.lang)
            var text = c.resources.getQuantityString(R.plurals.n_payday_body, due.size, due.size, rupees(total))
            val b = NotificationCompat.Builder(app, Reminders.CH_PAYDAY)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(c.getString(R.string.n_payday_title))
                .setContentIntent(Reminders.openApp(app, Reminders.OPEN_MONTH, 21))
                .addAction(0, c.getString(R.string.n_see), Reminders.openApp(app, Reminders.OPEN_MONTH, 22))
                .setAutoCancel(true)
            // Backup reminder: merged into the pay-day one, every third month, only if no export in 90 days.
            val quarterly = today.monthValue % 3 == 1
            val stale = System.currentTimeMillis() - s.lastExportAt > TimeUnit.DAYS.toMillis(90)
            if (quarterly && stale && today.dayOfMonth == s.paydayDay.coerceAtMost(today.lengthOfMonth())) {
                text += "\n" + c.getString(R.string.n_backup)
                b.addAction(0, c.getString(R.string.n_backup_action), Reminders.openApp(app, Reminders.OPEN_BACKUP, 23))
            }
            b.setContentText(text).setStyle(NotificationCompat.BigTextStyle().bigText(text))
            @Suppress("MissingPermission")
            NotificationManagerCompat.from(app).notify(Reminders.ID_PAYDAY, b.build())
            return Result.success()
        } finally {
            Reminders.scheduleAll(app)
        }
    }
}

/** "Haan, sab aaye": writes PRESENT rows without opening the app (AC-11). */
class AllCameReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                app.container.repo.confirmAll(LocalDate.now())
                val c = Reminders.localized(app)
                val nm = NotificationManagerCompat.from(app)
                if (Reminders.canNotify(app)) {
                    val n = NotificationCompat.Builder(app, Reminders.CH_DAILY)
                        .setSmallIcon(R.drawable.ic_notification)
                        .setContentTitle(c.getString(R.string.n_done))
                        .setTimeoutAfter(3_000)
                        .setSilent(true)
                        .setAutoCancel(true)
                        .build()
                    @Suppress("MissingPermission")
                    nm.notify(Reminders.ID_EVENING, n)
                    if (Build.VERSION.SDK_INT < 26) {
                        kotlinx.coroutines.delay(3_000)
                        nm.cancel(Reminders.ID_EVENING)
                    }
                } else {
                    nm.cancel(Reminders.ID_EVENING)
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** Re-plans reminders after a reboot, a time change or an app update (AC-19). */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Reminders.scheduleAll(context)
    }
}
