package com.kaamwalikhata.payroll

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import kotlin.random.Random

/** Worked examples E1 to E8 from spec section 2.8 (AC-12) and the add-up property (AC-13). */
class WorkedExamplesTest {

    private val dec = YearMonth.of(2026, 12)
    private val sundayOff = 1 shl 6
    private fun d(day: Int, month: Int = 12, year: Int = 2026) = LocalDate.of(year, month, day)
    private fun rs(rupees: Long) = rupees * 100

    private fun compute(
        terms: PersonTerms,
        rates: List<Rate>,
        marks: List<DayMark> = emptyList(),
        money: List<Money> = emptyList(),
        closed: List<ClosedMonth> = emptyList(),
        recovered: List<Recovered> = emptyList(),
        month: YearMonth = dec,
    ) = Payroll.computeMonth(terms, rates, marks, money, closed, recovered, month, month.atEndOfMonth())

    private val e1Terms = PersonTerms(
        payType = PayType.MONTHLY, weeklyOffMask = sundayOff, paidLeaveHalfDays = 4, startDate = d(1),
    )
    private val e1Marks = listOf(
        DayMark(d(2), DayStatus.ABSENT),
        DayMark(d(3), DayStatus.ABSENT),
        DayMark(d(4), DayStatus.ABSENT),
        DayMark(d(5), DayStatus.HALF_DAY),
        DayMark(d(13), DayStatus.OFF_DAY_WORKED), // a Sunday
    )
    private val e1Advance = Money("adv1", d(10), MoneyType.ADVANCE, rs(2000), RecoveryMode.FULL)

    @Test
    fun e1_maidWithLeaveOffDayAndAdvance() {
        val r = compute(e1Terms, listOf(Rate(d(1), rs(6000))), e1Marks, listOf(e1Advance))
        assertEquals(rs(6000), r.basePaise)
        assertEquals(rs(300), r.leaveDeductionPaise)
        assertEquals(rs(200), r.offDayPayPaise)
        assertEquals(rs(5900), r.earnedPaise)
        assertEquals(rs(2000), r.recoveryPaise)
        assertEquals(rs(3900), r.payablePaise)
        assertEquals(7, r.leaveUsedHalf)
        assertEquals(4, r.leaveFreeUsedHalf)
        assertEquals(3, r.leaveCutHalf)
    }

    @Test
    fun e2_cookJoinsMidMonth() {
        val nov = YearMonth.of(2026, 11)
        val terms = PersonTerms(payType = PayType.MONTHLY, paidLeaveHalfDays = 4, startDate = d(16, 11))
        val r = compute(terms, listOf(Rate(d(16, 11), rs(9000))), month = nov)
        assertEquals(rs(4500), r.basePaise)
        assertEquals(2, r.allowanceHalf) // 1 day
        assertEquals(rs(4500), r.payablePaise)
    }

    @Test
    fun e3_milkPerLitre() {
        val terms = PersonTerms(payType = PayType.PER_UNIT, defaultQtyMilli = 1000, startDate = d(1))
        val marks = listOf(
            DayMark(d(4), DayStatus.ABSENT, 0),
            DayMark(d(9), DayStatus.ABSENT, 0),
            DayMark(d(1), DayStatus.PRESENT, 2000),
            DayMark(d(15), DayStatus.PRESENT, 2000),
            DayMark(d(31), DayStatus.PRESENT, 2000),
        )
        val r = compute(terms, listOf(Rate(d(1), rs(64))), marks)
        assertEquals(32_000L, r.totalQtyMilli)
        assertEquals(rs(2048), r.payablePaise)
    }

    @Test
    fun e4_driverAdvanceInstalment() {
        val terms = PersonTerms(payType = PayType.MONTHLY, startDate = d(1))
        val adv = Money("a", d(3), MoneyType.ADVANCE, rs(5000), RecoveryMode.INSTALMENT, rs(1000))
        val r = compute(terms, listOf(Rate(d(1), rs(15000))), money = listOf(adv))
        assertEquals(rs(1000), r.recoveryPaise)
        assertEquals(rs(14000), r.payablePaise)
        assertEquals(rs(4000), r.advanceOutstandingAfterPaise)
    }

    @Test
    fun e5_partialPaymentCarriesForward() {
        val rates = listOf(Rate(d(1), rs(6000)))
        val decResult = compute(e1Terms, rates, e1Marks, listOf(e1Advance))
        val carryOut = Payroll.carryOut(decResult, rs(3000))
        assertEquals(rs(900), carryOut)

        val settlement = ClosedMonth("s1", dec, carryOut)
        val payment = Money("p1", d(31), MoneyType.PAYMENT, rs(3000), settlementId = "s1")
        val jan = compute(
            e1Terms, rates, e1Marks, listOf(e1Advance, payment),
            closed = listOf(settlement),
            recovered = listOf(Recovered("s1", "adv1", rs(2000))),
            month = YearMonth.of(2027, 1),
        )
        assertEquals(rs(900), jan.carryInPaise)
        assertEquals(0L, jan.recoveryPaise)
        assertEquals(rs(6900), jan.payablePaise)
    }

    @Test
    fun e6_dailyCleaner() {
        val terms = PersonTerms(payType = PayType.DAILY, weeklyOffMask = sundayOff, startDate = d(1))
        val marks = listOf(
            DayMark(d(2), DayStatus.ABSENT), DayMark(d(3), DayStatus.ABSENT),
            DayMark(d(8), DayStatus.ABSENT), DayMark(d(9), DayStatus.ABSENT),
            DayMark(d(10), DayStatus.HALF_DAY), DayMark(d(11), DayStatus.HALF_DAY),
        )
        val r = compute(terms, listOf(Rate(d(1), rs(300))), marks)
        assertEquals(44, r.daysWorkedHalf) // 22 day-equivalents
        assertEquals(rs(6600), r.payablePaise)
    }

    @Test
    fun e7_midMonthRaise() {
        val terms = PersonTerms(payType = PayType.MONTHLY, startDate = d(1, 1))
        val rates = listOf(Rate(d(1, 1), rs(6000)), Rate(d(16), rs(7000)))
        // Earlier months settled so nothing carries in.
        val closed = listOf(ClosedMonth("nov", YearMonth.of(2026, 11), 0))
        val r = compute(terms, rates, closed = closed)
        assertEquals(rs(6516), r.basePaise)
        assertEquals(0L, r.carryInPaise)
        assertEquals(rs(6516), r.payablePaise)
    }

    @Test
    fun e8_helperLeavesWithAdvancePending() {
        val terms = PersonTerms(payType = PayType.MONTHLY, startDate = d(1), endDate = d(10))
        val adv = Money("a", d(2), MoneyType.ADVANCE, rs(3000), RecoveryMode.INSTALMENT, rs(1000))
        val r = compute(terms, listOf(Rate(d(1), rs(6000))), money = listOf(adv))
        assertTrue(r.isFinal)
        assertEquals(rs(2000), r.basePaise)
        assertEquals(rs(2000), r.recoveryPaise)
        assertEquals(0L, r.payablePaise)
        assertEquals(rs(1000), r.advanceOutstandingAfterPaise)
    }

    @Test
    fun ac6_noTapsFullMonthPaysFullSalary() {
        val terms = PersonTerms(payType = PayType.MONTHLY, weeklyOffMask = sundayOff, paidLeaveHalfDays = 4, startDate = d(1))
        val r = compute(terms, listOf(Rate(d(1), rs(8000))))
        assertEquals(rs(8000), r.payablePaise)
        assertTrue(r.days.filter { !Payroll.isWeeklyOff(sundayOff, it.date) }.all { it.resolved == Resolved.PRESENT_AUTO })
    }

    @Test
    fun liveTotalsCountOnlyDaysUpToToday() {
        val terms = PersonTerms(payType = PayType.MONTHLY, startDate = d(1))
        val r = Payroll.computeMonth(terms, listOf(Rate(d(1), rs(3100))), emptyList(), emptyList(), emptyList(), emptyList(), dec, d(10))
        assertEquals(rs(1000), r.basePaise)
        assertEquals(Resolved.FUTURE, r.days[20].resolved)
    }

    @Test
    fun unsettledEarlierMonthsCarryIn() {
        val terms = PersonTerms(payType = PayType.MONTHLY, startDate = d(1, 11))
        val rates = listOf(Rate(d(1, 11), rs(5000)))
        val paidInNov = Money("p", d(20, 11), MoneyType.PAYMENT, rs(1000))
        val r = compute(terms, rates, money = listOf(paidInNov))
        assertEquals(rs(4000), r.carryInPaise)
        assertEquals(rs(9000), r.payablePaise)
    }

    @Test
    fun overpaymentReducesNextMonth() {
        val terms = PersonTerms(payType = PayType.MONTHLY, startDate = d(1))
        val rates = listOf(Rate(d(1), rs(5000)))
        val decR = compute(terms, rates)
        val carry = Payroll.carryOut(decR, rs(6000))
        assertEquals(rs(-1000), carry)
        val jan = compute(terms, rates, closed = listOf(ClosedMonth("s", dec, carry)), month = YearMonth.of(2027, 1))
        assertEquals(rs(4000), jan.payablePaise)
    }

    /** AC-13: for random months the displayed lines always add up to the payable. */
    @Test
    fun ac13_linesAlwaysAddUp() {
        val rnd = Random(42)
        repeat(3000) {
            val month = YearMonth.of(2026, 1 + rnd.nextInt(12))
            val payType = PayType.values()[rnd.nextInt(3)]
            val start = month.atDay(1).minusDays(rnd.nextLong(0, 40))
            val end = if (rnd.nextInt(4) == 0) month.atDay(1 + rnd.nextInt(month.lengthOfMonth())) else null
            val terms = PersonTerms(
                payType = payType,
                weeklyOffMask = rnd.nextInt(128) and rnd.nextInt(128),
                paidLeaveHalfDays = rnd.nextInt(0, 17),
                cutPayForExtraLeave = rnd.nextBoolean(),
                payForOffDayWork = rnd.nextBoolean(),
                unmarkedCountsPresent = rnd.nextBoolean(),
                defaultQtyMilli = 500 * rnd.nextInt(1, 5),
                startDate = start,
                endDate = end,
            )
            val rates = mutableListOf(Rate(start, rnd.nextLong(1, 30_000) * 100 + rnd.nextLong(0, 100)))
            if (rnd.nextBoolean()) rates += Rate(month.atDay(1 + rnd.nextInt(month.lengthOfMonth())), rnd.nextLong(1, 30_000) * 100)
            val marks = (1..month.lengthOfMonth()).filter { rnd.nextInt(4) == 0 }.map {
                DayMark(
                    month.atDay(it), DayStatus.values()[rnd.nextInt(5)],
                    if (payType == PayType.PER_UNIT) 250 * rnd.nextInt(0, 9) else null,
                    if (rnd.nextInt(6) == 0) rnd.nextLong(1, 500) * 100 else 0,
                )
            }
            val money = (0 until rnd.nextInt(0, 5)).map { i ->
                Money(
                    "m$i", month.atDay(1 + rnd.nextInt(month.lengthOfMonth())), MoneyType.values()[rnd.nextInt(4)],
                    rnd.nextLong(1, 20_000) * 100, RecoveryMode.values()[rnd.nextInt(2)], rnd.nextLong(1, 5_000) * 100,
                )
            }
            val r = compute(terms, rates, marks, money, month = month)
            val sum = r.basePaise - r.leaveDeductionPaise + r.offDayPayPaise + r.extrasPaise + r.bonusPaise +
                r.carryInPaise - r.recoveryPaise - r.priorPaymentsPaise
            assertEquals(sum, r.payablePaise)
            assertTrue(r.earnedPaise >= 0)
            listOf(r.basePaise, r.leaveDeductionPaise, r.offDayPayPaise, r.extrasPaise, r.bonusPaise)
                .forEach { assertEquals(0L, it % 100) }
            assertTrue(r.recoveryPaise <= maxOf(0, r.grossPaise))
        }
    }
}
