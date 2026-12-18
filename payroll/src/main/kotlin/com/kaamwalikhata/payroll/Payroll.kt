package com.kaamwalikhata.payroll

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

/*
 * Kaamwali Khata pay maths (spec section 2.8, rules R1 to R13).
 *
 * Pure Kotlin with no Android imports. Money is Long paise, quantities are Int milli-units
 * (1 litre = 1000), dates are java.time.LocalDate. Every displayed line is rounded to a
 * whole rupee (R9) and the payable is built from the rounded lines, so a slip always adds up.
 */

enum class PayType { MONTHLY, DAILY, PER_UNIT }

enum class DayStatus { PRESENT, ABSENT, HALF_DAY, PAID_HOLIDAY, OFF_DAY_WORKED }

enum class MoneyType { ADVANCE, BONUS, EXTRA, PAYMENT }

enum class RecoveryMode { FULL, INSTALMENT }

/** What the app knows about one helper or vendor that matters for pay. */
data class PersonTerms(
    val payType: PayType,
    /** Bit 0 Monday ... bit 6 Sunday. */
    val weeklyOffMask: Int = 0,
    /** Paid-leave allowance per month in half days (2 days = 4). */
    val paidLeaveHalfDays: Int = 0,
    val cutPayForExtraLeave: Boolean = true,
    val payForOffDayWork: Boolean = true,
    val unmarkedCountsPresent: Boolean = true,
    val defaultQtyMilli: Int = 0,
    val startDate: LocalDate,
    /** Last working day, set when the person leaves. */
    val endDate: LocalDate? = null,
)

/** Monthly salary, daily wage or rate per unit (paise per 1 unit), from a date onwards. */
data class Rate(val effectiveFrom: LocalDate, val amountPaise: Long)

/** A stored exception or confirmation for one date. A missing date means the R1 default. */
data class DayMark(
    val date: LocalDate,
    val status: DayStatus,
    val qtyMilli: Int? = null,
    val extraPaise: Long = 0,
)

data class Money(
    val id: String,
    val date: LocalDate,
    val type: MoneyType,
    val amountPaise: Long,
    val recoveryMode: RecoveryMode = RecoveryMode.FULL,
    val instalmentPaise: Long? = null,
    /** Set on the PAYMENT that a settlement created. */
    val settlementId: String? = null,
    val createdAt: Long = 0,
)

/** A closed (non-deleted) settlement of an earlier or the same month. */
data class ClosedMonth(val id: String, val month: YearMonth, val carryOutPaise: Long)

/** Part of an advance recovered in a settlement. */
data class Recovered(val settlementId: String, val advanceId: String, val amountPaise: Long)

/** How a calendar date resolves after applying R1 to the stored marks. */
enum class Resolved {
    NOT_EMPLOYED, FUTURE, PRESENT_AUTO, PRESENT, ABSENT, HALF_DAY, PAID_HOLIDAY, OFF, OFF_WORKED, UNMARKED
}

data class DayInfo(
    val date: LocalDate,
    val resolved: Resolved,
    /** Delivered quantity for per-unit vendors, 0 otherwise. */
    val qtyMilli: Int,
    /** True when a row is stored for this date (not an automatic default). */
    val explicit: Boolean,
    val extraPaise: Long,
)

data class AdvanceTake(val advanceId: String, val amountPaise: Long)

data class MonthResult(
    val month: YearMonth,
    val employed: Boolean,
    /** True when the person's last working day falls in this month. */
    val isFinal: Boolean,
    val payType: PayType,
    /** Salary for MONTHLY, or the whole earned amount for DAILY and PER_UNIT. */
    val basePaise: Long,
    val leaveDeductionPaise: Long,
    val offDayPayPaise: Long,
    val earnedPaise: Long,
    val extrasPaise: Long,
    val bonusPaise: Long,
    val carryInPaise: Long,
    val grossPaise: Long,
    val recoveryPaise: Long,
    val recoveries: List<AdvanceTake>,
    val priorPaymentsPaise: Long,
    val payablePaise: Long,
    /** Advance still outstanding after this month's recovery. */
    val advanceOutstandingAfterPaise: Long,
    val daysWorkedHalf: Int,
    val leaveUsedHalf: Int,
    val leaveFreeUsedHalf: Int,
    val leaveCutHalf: Int,
    val allowanceHalf: Int,
    val totalQtyMilli: Long,
    val days: List<DayInfo>,
)

object Payroll {

    private val HUNDRED = BigDecimal(100)

    fun isWeeklyOff(mask: Int, date: LocalDate): Boolean =
        (mask shr (date.dayOfWeek.value - 1)) and 1 == 1

    /** Rate on a date: the revision with the latest effectiveFrom on or before it (R2). */
    fun rateOn(rates: List<Rate>, date: LocalDate): Long {
        if (rates.isEmpty()) return 0
        val sorted = rates.sortedBy { it.effectiveFrom }
        return (sorted.lastOrNull { !it.effectiveFrom.isAfter(date) } ?: sorted.first()).amountPaise
    }

    /** Rounds exact paise to the nearest whole rupee, half up (R9). */
    fun roundRupee(paise: BigDecimal): Long =
        paise.divide(HUNDRED, 0, RoundingMode.HALF_UP).toLong() * 100

    fun roundRupee(paise: Long): Long = roundRupee(BigDecimal(paise))

    /**
     * Computes every line of R10 for one person and month.
     *
     * @param asOf last date counted (inclusive). Pass today for live totals, or the month's
     *   last day (or the person's last working day) for a settlement. Later days are ignored.
     * @param closed non-deleted settlements of this person.
     * @param recovered recovery rows of those settlements.
     */
    fun computeMonth(
        terms: PersonTerms,
        rates: List<Rate>,
        marks: List<DayMark>,
        money: List<Money>,
        closed: List<ClosedMonth>,
        recovered: List<Recovered>,
        month: YearMonth,
        asOf: LocalDate,
    ): MonthResult {
        val marksByDate = marks.associateBy { it.date }
        val work = computeWork(terms, rates, marksByDate, money, month, asOf)

        // Carry in (R10, R11): last closed settlement before M, plus every unsettled month since.
        val lastClosed = closed.filter { it.month < month }.maxByOrNull { it.month }
        var carryIn = lastClosed?.carryOutPaise ?: 0L
        val startMonth = YearMonth.from(terms.startDate)
        var m = lastClosed?.month?.plusMonths(1) ?: startMonth
        if (m < startMonth) m = startMonth
        while (m < month) {
            val w = computeWork(terms, rates, marksByDate, money, m, m.atEndOfMonth())
            carryIn += w.earned + w.extras + w.bonus - w.priorPayments
            m = m.plusMonths(1)
        }

        val gross = carryIn + work.earned + work.extras + work.bonus

        // Advances (R6). Recoveries made in this or later months are not counted, so a
        // closed month recomputes as it was before closing.
        val monthOfSettlement = closed.associate { it.id to it.month }
        val recoveredSoFar = recovered
            .filter { (monthOfSettlement[it.settlementId] ?: YearMonth.of(9999, 12)) < month }
            .groupBy { it.advanceId }
            .mapValues { (_, v) -> v.sumOf { it.amountPaise } }
        val advances = money
            .filter { it.type == MoneyType.ADVANCE && !it.date.isAfter(month.atEndOfMonth()) }
            .sortedWith(compareBy<Money>({ it.date }, { it.createdAt }, { it.id }))
        var totalOutstanding = 0L
        val dues = ArrayList<Pair<String, Long>>()
        for (a in advances) {
            val outstanding = a.amountPaise - (recoveredSoFar[a.id] ?: 0L)
            if (outstanding <= 0) continue
            totalOutstanding += outstanding
            val due = if (work.isFinal || a.recoveryMode == RecoveryMode.FULL) {
                outstanding
            } else {
                minOf(a.instalmentPaise ?: outstanding, outstanding)
            }
            if (due > 0) dues += a.id to due
        }
        var left = minOf(dues.sumOf { it.second }, maxOf(0L, gross))
        val takes = ArrayList<AdvanceTake>()
        for ((id, due) in dues) {
            if (left <= 0) break
            val take = minOf(due, left)
            takes += AdvanceTake(id, take)
            left -= take
        }
        val recovery = takes.sumOf { it.amountPaise }
        val payable = gross - recovery - work.priorPayments

        return MonthResult(
            month = month,
            employed = work.employed,
            isFinal = work.isFinal,
            payType = terms.payType,
            basePaise = work.base,
            leaveDeductionPaise = work.deduction,
            offDayPayPaise = work.offDay,
            earnedPaise = work.earned,
            extrasPaise = work.extras,
            bonusPaise = work.bonus,
            carryInPaise = carryIn,
            grossPaise = gross,
            recoveryPaise = recovery,
            recoveries = takes,
            priorPaymentsPaise = work.priorPayments,
            payablePaise = payable,
            advanceOutstandingAfterPaise = totalOutstanding - recovery,
            daysWorkedHalf = work.daysWorkedHalf,
            leaveUsedHalf = work.leaveUsedHalf,
            leaveFreeUsedHalf = work.leaveFreeHalf,
            leaveCutHalf = work.leaveCutHalf,
            allowanceHalf = work.allowanceHalf,
            totalQtyMilli = work.totalQtyMilli,
            days = work.days,
        )
    }

    /** Resolves one date with R1. */
    fun resolveDay(terms: PersonTerms, mark: DayMark?, date: LocalDate): DayInfo {
        val off = isWeeklyOff(terms.weeklyOffMask, date)
        val extra = mark?.extraPaise ?: 0L
        if (terms.payType == PayType.PER_UNIT) {
            if (mark != null) {
                val qty = when {
                    mark.status == DayStatus.ABSENT -> 0
                    mark.qtyMilli != null -> mark.qtyMilli
                    off -> 0
                    else -> terms.defaultQtyMilli
                }
                val r = when {
                    qty == 0 && off -> Resolved.OFF
                    qty == 0 -> Resolved.ABSENT
                    off -> Resolved.OFF_WORKED
                    else -> Resolved.PRESENT
                }
                return DayInfo(date, r, qty, true, extra)
            }
            return if (off) DayInfo(date, Resolved.OFF, 0, false, 0)
            else DayInfo(date, Resolved.PRESENT_AUTO, terms.defaultQtyMilli, false, 0)
        }
        if (off) {
            val worked = mark?.status == DayStatus.OFF_DAY_WORKED || mark?.status == DayStatus.PRESENT
            return DayInfo(date, if (worked) Resolved.OFF_WORKED else Resolved.OFF, 0, mark != null, extra)
        }
        val r = when (mark?.status) {
            DayStatus.PRESENT, DayStatus.OFF_DAY_WORKED -> Resolved.PRESENT
            DayStatus.ABSENT -> Resolved.ABSENT
            DayStatus.HALF_DAY -> Resolved.HALF_DAY
            DayStatus.PAID_HOLIDAY -> Resolved.PAID_HOLIDAY
            null -> if (terms.unmarkedCountsPresent || terms.payType != PayType.DAILY) Resolved.PRESENT_AUTO
            else Resolved.UNMARKED
        }
        return DayInfo(date, r, 0, mark != null, extra)
    }

    private class Work(
        val employed: Boolean,
        val isFinal: Boolean,
        val base: Long,
        val deduction: Long,
        val offDay: Long,
        val earned: Long,
        val extras: Long,
        val bonus: Long,
        val priorPayments: Long,
        val daysWorkedHalf: Int,
        val leaveUsedHalf: Int,
        val leaveFreeHalf: Int,
        val leaveCutHalf: Int,
        val allowanceHalf: Int,
        val totalQtyMilli: Long,
        val days: List<DayInfo>,
    )

    private fun computeWork(
        terms: PersonTerms,
        rates: List<Rate>,
        marksByDate: Map<LocalDate, DayMark>,
        money: List<Money>,
        month: YearMonth,
        asOf: LocalDate,
    ): Work {
        val monthStart = month.atDay(1)
        val monthEnd = month.atEndOfMonth()
        val dim = month.lengthOfMonth()
        val empStart = maxOf(terms.startDate, monthStart)
        val empEnd = minOf(terms.endDate ?: monthEnd, monthEnd)
        val employed = !empStart.isAfter(empEnd)
        val isFinal = terms.endDate != null && employed && !terms.endDate.isAfter(monthEnd)
        val countEnd = minOf(empEnd, asOf)

        val days = ArrayList<DayInfo>(dim)
        var d = monthStart
        while (!d.isAfter(monthEnd)) {
            days += when {
                d.isBefore(empStart) || d.isAfter(empEnd) -> DayInfo(d, Resolved.NOT_EMPLOYED, 0, false, 0)
                d.isAfter(asOf) -> DayInfo(d, Resolved.FUTURE, 0, false, 0)
                else -> resolveDay(terms, marksByDate[d], d)
            }
            d = d.plusDays(1)
        }
        val counted = days.filter { it.resolved != Resolved.NOT_EMPLOYED && it.resolved != Resolved.FUTURE }

        // Money entries dated in the month.
        val inMonth = money.filter { YearMonth.from(it.date) == month }
        val extras = roundRupee(
            counted.sumOf { it.extraPaise } + inMonth.filter { it.type == MoneyType.EXTRA }.sumOf { it.amountPaise }
        )
        val bonus = roundRupee(inMonth.filter { it.type == MoneyType.BONUS }.sumOf { it.amountPaise })
        val prior = inMonth.filter { it.type == MoneyType.PAYMENT && it.settlementId == null }.sumOf { it.amountPaise }

        if (!employed || countEnd.isBefore(empStart)) {
            return Work(employed, isFinal, 0, 0, 0, 0, extras, bonus, prior, 0, 0, 0, 0, 0, 0, days)
        }

        val full = empStart == monthStart && empEnd == monthEnd
        val employedWhole = (empEnd.toEpochDay() - empStart.toEpochDay() + 1).toInt()
        val allowance = if (full) terms.paidLeaveHalfDays
        else (terms.paidLeaveHalfDays.toLong() * employedWhole / dim).toInt()

        // Leave in half days on scheduled days, earliest first (R4).
        val leaveHalves = ArrayList<Pair<LocalDate, Int>>()
        for (day in counted) {
            when (day.resolved) {
                Resolved.ABSENT -> leaveHalves += day.date to 2
                Resolved.HALF_DAY -> leaveHalves += day.date to 1
                else -> {}
            }
        }
        val leaveUsed = leaveHalves.sumOf { it.second }
        val leaveFree = minOf(allowance, leaveUsed)

        var base = 0L
        var deduction = 0L
        var offDay = 0L
        var worked = 0
        var leaveCut = 0
        var qtyTotal = 0L

        when (terms.payType) {
            PayType.MONTHLY -> {
                // Base by rate segments (R2, R3), each segment rounded as its own line (E7).
                val divisor = if (full) dim else 30
                val segments = ArrayList<LongArray>() // [rate, days]
                for (day in counted) {
                    val r = rateOn(rates, day.date)
                    val last = segments.lastOrNull()
                    if (last != null && last[0] == r) last[1]++ else segments += longArrayOf(r, 1)
                }
                for (seg in segments) {
                    base += roundRupee(
                        BigDecimal(seg[0]).multiply(BigDecimal(seg[1])).divide(BigDecimal(divisor), 6, RoundingMode.HALF_UP)
                    )
                }
                if (!full) {
                    val maxRate = counted.maxOfOrNull { rateOn(rates, it.date) } ?: 0L
                    base = minOf(base, roundRupee(maxRate))
                }
                // Deduction for leave beyond the allowance (R4).
                if (terms.cutPayForExtraLeave) {
                    var free = allowance
                    var exact = BigDecimal.ZERO
                    for ((date, halves) in leaveHalves) {
                        val covered = minOf(free, halves)
                        free -= covered
                        val cut = halves - covered
                        if (cut > 0) {
                            leaveCut += cut
                            exact = exact.add(
                                BigDecimal(rateOn(rates, date)).multiply(BigDecimal(cut)).divide(BigDecimal(60), 6, RoundingMode.HALF_UP)
                            )
                        }
                    }
                    deduction = roundRupee(exact)
                }
                // Work on a weekly-off day (R5).
                if (terms.payForOffDayWork) {
                    var exact = BigDecimal.ZERO
                    for (day in counted) if (day.resolved == Resolved.OFF_WORKED) {
                        exact = exact.add(BigDecimal(rateOn(rates, day.date)).divide(BigDecimal(30), 6, RoundingMode.HALF_UP))
                    }
                    offDay = roundRupee(exact)
                }
                // Keep the lines adding up: earned is floored at 0 by capping the deduction.
                deduction = minOf(deduction, base + offDay)
                for (day in counted) worked += halvesWorked(day.resolved)
            }

            PayType.DAILY -> {
                var free = allowance
                var exact = BigDecimal.ZERO
                for (day in counted) {
                    val r = BigDecimal(rateOn(rates, day.date))
                    val half = r.divide(BigDecimal(2), 6, RoundingMode.HALF_UP)
                    when (day.resolved) {
                        Resolved.PRESENT_AUTO, Resolved.PRESENT, Resolved.PAID_HOLIDAY -> exact = exact.add(r)
                        Resolved.OFF_WORKED -> if (terms.payForOffDayWork) exact = exact.add(r)
                        Resolved.HALF_DAY, Resolved.ABSENT -> {
                            val halves = if (day.resolved == Resolved.HALF_DAY) 1 else 2
                            val worked2 = 2 - halves
                            val covered = minOf(free, halves)
                            free -= covered
                            leaveCut += halves - covered
                            exact = exact.add(half.multiply(BigDecimal(worked2 + covered)))
                        }
                        else -> {}
                    }
                    worked += halvesWorked(day.resolved)
                }
                base = roundRupee(exact)
            }

            PayType.PER_UNIT -> {
                var exact = BigDecimal.ZERO
                for (day in counted) {
                    if (day.qtyMilli > 0) {
                        qtyTotal += day.qtyMilli
                        exact = exact.add(
                            BigDecimal(rateOn(rates, day.date)).multiply(BigDecimal(day.qtyMilli)).divide(BigDecimal(1000), 6, RoundingMode.HALF_UP)
                        )
                        worked += 2
                    }
                }
                base = roundRupee(exact)
            }
        }

        val earned = base - deduction + offDay
        return Work(
            employed = true,
            isFinal = isFinal,
            base = base,
            deduction = deduction,
            offDay = offDay,
            earned = earned,
            extras = extras,
            bonus = bonus,
            priorPayments = prior,
            daysWorkedHalf = worked,
            leaveUsedHalf = if (terms.payType == PayType.PER_UNIT) 0 else leaveUsed,
            leaveFreeHalf = if (terms.payType == PayType.PER_UNIT) 0 else leaveFree,
            leaveCutHalf = leaveCut,
            allowanceHalf = if (terms.payType == PayType.PER_UNIT) 0 else allowance,
            totalQtyMilli = qtyTotal,
            days = days,
        )
    }

    private fun halvesWorked(r: Resolved): Int = when (r) {
        Resolved.PRESENT_AUTO, Resolved.PRESENT, Resolved.PAID_HOLIDAY, Resolved.OFF_WORKED -> 2
        Resolved.HALF_DAY -> 1
        else -> 0
    }

    /** The R10 settlement after paying [paidPaise]: the signed amount carried to next month. */
    fun carryOut(result: MonthResult, paidPaise: Long): Long = result.payablePaise - paidPaise
}
