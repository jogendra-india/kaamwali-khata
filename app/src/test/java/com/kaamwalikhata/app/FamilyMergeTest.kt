package com.kaamwalikhata.app

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaamwalikhata.app.data.BackupJson
import com.kaamwalikhata.app.data.KhataDb
import com.kaamwalikhata.app.data.PayMode
import com.kaamwalikhata.app.data.PersonForm
import com.kaamwalikhata.app.data.Repository
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.MoneyType
import com.kaamwalikhata.payroll.PayType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** Two phones, one khata, through a file: what each phone changed ends up on both. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class FamilyMergeTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var dbA: KhataDb
    private lateinit var dbB: KhataDb
    private lateinit var a: Repository
    private lateinit var b: Repository
    private val nov = YearMonth.of(2026, 11)

    @Before
    fun setUp() {
        dbA = Room.inMemoryDatabaseBuilder(app, KhataDb::class.java).allowMainThreadQueries().build()
        dbB = Room.inMemoryDatabaseBuilder(app, KhataDb::class.java).allowMainThreadQueries().build()
        a = Repository(dbA)
        b = Repository(dbB)
    }

    @After
    fun tearDown() {
        dbA.close(); dbB.close()
    }

    private fun maid(name: String) = PersonForm(
        name = name, role = Role.MAID, payType = PayType.MONTHLY, amountPaise = 6000_00L,
        unit = null, defaultQtyMilli = null, weeklyOffMask = 0, startDate = nov.atDay(1),
        phone = null, photoUri = null, paidLeaveHalfDays = 0,
        cutPayForExtraLeave = true, payForOffDayWork = true, unmarkedCountsPresent = true,
    )

    /** What "Send to the other phone" carries: the same JSON as a backup. */
    private suspend fun send(from: Repository, to: Repository): Int {
        Thread.sleep(5) // a later change has a later time
        return to.mergeData(BackupJson.decode(BackupJson.encode(from.exportData(), System.currentTimeMillis())))
    }

    private suspend fun payable(r: Repository, name: String) =
        r.current().all.single { it.person.name == name }.computeForSettlement(nov).payablePaise

    @Test
    fun aNewPhoneJoinsTheKhataAndChangesTravelBothWays() = runBlocking {
        val sunita = a.addPerson(maid("Sunita"))
        a.setHouseholdName("Flat 402")
        a.setDay(sunita, nov.atDay(10), DayStatus.ABSENT)
        b.householdId() // the new phone made its own empty home on first open

        send(a, b)
        var snap = b.current()
        assertEquals("Flat 402", snap.household!!.name)
        assertEquals(1, snap.homes.size) // the empty home gave way, no second home
        assertEquals(5800_00L, payable(b, "Sunita"))

        // Each phone changes something different.
        val kamla = b.addPerson(maid("Kamla"))
        b.addMoney(sunita, MoneyType.ADVANCE, 1000_00L, nov.atDay(12), null)
        a.setDay(sunita, nov.atDay(11), DayStatus.ABSENT)
        send(b, a)
        send(a, b)
        for (r in listOf(a, b)) {
            snap = r.current()
            assertEquals(setOf("Sunita", "Kamla"), snap.all.map { it.person.name }.toSet())
            assertEquals(5600_00L - 1000_00L, payable(r, "Sunita"))
        }

        // The same day changed on both phones: the later change is kept on both.
        a.setDay(sunita, nov.atDay(20), DayStatus.HALF_DAY)
        Thread.sleep(5)
        b.setDay(sunita, nov.atDay(20), DayStatus.ABSENT)
        send(a, b)
        send(b, a)
        for (r in listOf(a, b)) {
            assertEquals(DayStatus.ABSENT, r.current().byId(sunita)!!.dayEntry(nov.atDay(20))?.status)
        }

        // A delete travels too.
        b.deletePerson(kamla)
        send(b, a)
        assertNull(a.current().byId(kamla))

        // Nothing new the second time.
        assertEquals(0, send(b, a))
    }

    @Test
    fun theSameMonthSettledOnBothPhonesIsPaidOnce() = runBlocking {
        val sunita = a.addPerson(maid("Sunita"))
        b.householdId()
        send(a, b)
        a.closeMonth(sunita, nov, 6000_00L, PayMode.CASH, LocalDate.of(2026, 12, 1))
        Thread.sleep(5)
        b.closeMonth(sunita, nov, 6000_00L, PayMode.UPI, LocalDate.of(2026, 12, 1))
        send(a, b)
        send(b, a)
        for (r in listOf(a, b)) {
            val p = r.current().byId(sunita)!!
            assertEquals(PayMode.UPI, p.settlementFor(nov)!!.mode)
            assertEquals(1, p.settlements.size)
            assertEquals(6000_00L, p.money.filter { it.type == MoneyType.PAYMENT }.sumOf { it.amountPaise })
        }
    }
}
