package com.kaamwalikhata.app.data

import com.kaamwalikhata.payroll.ClosedMonth
import com.kaamwalikhata.payroll.DayInfo
import com.kaamwalikhata.payroll.DayMark
import com.kaamwalikhata.payroll.Money
import com.kaamwalikhata.payroll.MonthResult
import com.kaamwalikhata.payroll.PayType
import com.kaamwalikhata.payroll.Payroll
import com.kaamwalikhata.payroll.PersonTerms
import com.kaamwalikhata.payroll.Rate
import com.kaamwalikhata.payroll.RecoveryMode
import com.kaamwalikhata.payroll.Recovered
import java.time.LocalDate
import java.time.YearMonth

fun Int.toDate(): LocalDate = LocalDate.ofEpochDay(toLong())
fun LocalDate.toDay(): Int = toEpochDay().toInt()
fun YearMonth.toInt(): Int = year * 100 + monthValue
fun Int.toMonth(): YearMonth = YearMonth.of(this / 100, this % 100)

/** Everything stored about one person, with the pay maths on top. */
data class PersonBundle(
    val person: PersonEntity,
    val rates: List<RateRevisionEntity>,
    val days: List<DayEntryEntity>,
    val money: List<MoneyEntryEntity>,
    val settlements: List<SettlementEntity>,
    val recoveries: List<AdvanceRecoveryEntity>,
) {
    val id: String get() = person.id
    val isVendor: Boolean get() = person.role.isVendor || person.payType == PayType.PER_UNIT

    val terms: PersonTerms by lazy {
        PersonTerms(
            payType = person.payType,
            weeklyOffMask = person.weeklyOffMask,
            paidLeaveHalfDays = person.paidLeaveHalfDays,
            cutPayForExtraLeave = person.cutPayForExtraLeave,
            payForOffDayWork = person.payForOffDayWork,
            unmarkedCountsPresent = person.unmarkedCountsPresent,
            defaultQtyMilli = person.defaultQtyMilli ?: 0,
            startDate = person.startDate.toDate(),
            endDate = person.endDate?.toDate(),
        )
    }

    private val payrollRates by lazy { rates.map { Rate(it.effectiveFrom.toDate(), it.amountPaise) } }
    private val marks by lazy { days.map { DayMark(it.date.toDate(), it.status, it.qtyMilli, it.extraPaise) } }
    private val dayByDate by lazy { days.associateBy { it.date } }
    private val payrollMoney by lazy {
        money.map {
            Money(
                it.id, it.date.toDate(), it.type, it.amountPaise,
                it.recoveryMode ?: RecoveryMode.FULL, it.instalmentPaise, it.settlementId, it.createdAt,
            )
        }
    }
    private val closed by lazy { settlements.map { ClosedMonth(it.id, it.month.toMonth(), it.carryOutPaise) } }
    private val recovered by lazy { recoveries.map { Recovered(it.settlementId, it.advanceId, it.amountPaise) } }

    fun compute(month: YearMonth, asOf: LocalDate): MonthResult =
        Payroll.computeMonth(terms, payrollRates, marks, payrollMoney, closed, recovered, month, asOf)

    /** Totals for a settlement: the whole month, or up to the last working day. */
    fun computeForSettlement(month: YearMonth): MonthResult = compute(month, month.atEndOfMonth())

    /** Live totals: days up to and including today (R1). */
    fun computeLive(month: YearMonth, today: LocalDate): MonthResult =
        compute(month, minOf(today, month.atEndOfMonth()))

    fun rateOn(date: LocalDate): Long = Payroll.rateOn(payrollRates, date)

    fun dayEntry(date: LocalDate): DayEntryEntity? = dayByDate[date.toDay()]

    fun resolve(date: LocalDate): DayInfo {
        val e = dayEntry(date)
        return Payroll.resolveDay(terms, e?.let { DayMark(date, it.status, it.qtyMilli, it.extraPaise) }, date)
    }

    fun isEmployedOn(date: LocalDate): Boolean {
        val start = person.startDate.toDate()
        val end = person.endDate?.toDate()
        return !date.isBefore(start) && (end == null || !date.isAfter(end))
    }

    fun isScheduled(date: LocalDate): Boolean =
        isEmployedOn(date) && !Payroll.isWeeklyOff(person.weeklyOffMask, date)

    fun settlementFor(month: YearMonth): SettlementEntity? = settlements.firstOrNull { it.month == month.toInt() }

    val latestClosedMonth: YearMonth? get() = settlements.maxOfOrNull { it.month }?.toMonth()

    /** A month is closed when it has a settlement or a later settlement covered it (R10, R12). */
    fun isClosed(month: YearMonth): Boolean {
        val latest = latestClosedMonth ?: return false
        return !month.isAfter(latest)
    }

    val hasLeft: Boolean get() = person.endDate != null
}

data class Snapshot(
    val household: HouseholdEntity?,
    val all: List<PersonBundle>,
    /** Every home, oldest first; [household] is the one being shown. */
    val homes: List<HouseholdEntity> = listOfNotNull(household),
) {
    val active: List<PersonBundle> get() = all.filter { !it.person.archived }
    val past: List<PersonBundle> get() = all.filter { it.person.archived }
    fun byId(id: String): PersonBundle? = all.firstOrNull { it.id == id }

    /** People shown on Today for a date: employed that day and not archived. */
    fun onDate(date: LocalDate): List<PersonBundle> = active.filter { it.isEmployedOn(date) }
}
