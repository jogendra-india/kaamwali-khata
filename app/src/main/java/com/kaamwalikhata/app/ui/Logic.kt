package com.kaamwalikhata.app.ui

import com.kaamwalikhata.app.data.PersonBundle
import com.kaamwalikhata.app.data.Snapshot
import java.time.LocalDate
import java.time.YearMonth

/** A day is "recorded" when someone was due and every due person has an explicit entry. */
fun dayRecorded(snap: Snapshot, date: LocalDate): Boolean {
    val due = snap.all.filter { it.isScheduled(date) && (!it.person.archived || it.hasLeft) }
    return due.isNotEmpty() && due.all { it.dayEntry(date) != null }
}

/** Days of [month] up to [today] that are recorded, for the month ring. */
fun recordedInMonth(snap: Snapshot, month: YearMonth, today: LocalDate): Int {
    val last = minOf(today, month.atEndOfMonth())
    var d = month.atDay(1)
    var n = 0
    while (!d.isAfter(last)) {
        if (dayRecorded(snap, d)) n++
        d = d.plusDays(1)
    }
    return n
}

/** Days closed in a row, ending today or yesterday. Never shown when it is below 2. */
fun streak(snap: Snapshot, today: LocalDate): Int {
    var d = if (dayRecorded(snap, today)) today else today.minusDays(1)
    var n = 0
    while (n < 400 && dayRecorded(snap, d)) {
        n++
        d = d.minusDays(1)
    }
    return n
}

/** Live payable for this month across active people (Today footer). */
fun monthSoFar(snap: Snapshot, month: YearMonth, today: LocalDate): Long =
    snap.active.sumOf { b -> monthPayable(b, month, today) }

fun monthPayable(b: PersonBundle, month: YearMonth, today: LocalDate): Long {
    b.settlementFor(month)?.let { return 0 }
    if (b.isClosed(month)) return 0
    val r = b.computeLive(month, today)
    return if (r.employed || r.carryInPaise != 0L) r.payablePaise else 0
}

/** People sorted the way the user arranged them, then by name. */
fun sorted(list: List<PersonBundle>): List<PersonBundle> =
    list.sortedWith(compareBy<PersonBundle> { it.person.sortOrder }.thenBy { it.person.name.lowercase() })

/** S8 is open from the 25th for the current month, any time for past months, any day for someone who left. */
fun canSettle(b: PersonBundle, month: YearMonth, today: LocalDate): Boolean {
    val current = YearMonth.from(today)
    if (b.hasLeft) return true
    if (month.isBefore(current)) return true
    return month == current && today.dayOfMonth >= 25
}

/**
 * The month that "Salary dein" settles: the leaving month for someone who left, last month
 * while it is unsettled (earlier unsettled months carry into it, R10), else this month.
 */
fun nextPayMonth(b: PersonBundle, today: LocalDate): YearMonth {
    val current = YearMonth.from(today)
    b.terms.endDate?.let { return YearMonth.from(it) }
    val last = current.minusMonths(1)
    val start = YearMonth.from(b.terms.startDate)
    return if (!last.isBefore(start) && !b.isClosed(last)) last else current
}
