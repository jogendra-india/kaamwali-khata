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
import com.kaamwalikhata.payroll.RecoveryMode
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** Data-layer checks for the acceptance tests that need the database (AC-7, 11, 14-17, 21). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class RepositoryTest {
    private lateinit var db: KhataDb
    private lateinit var repo: Repository

    private val nov = YearMonth.of(2026, 11)
    private val dec = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 18)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KhataDb::class.java)
            .allowMainThreadQueries()
            .build()
        repo = Repository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun maid(name: String = "Sunita", start: LocalDate = nov.atDay(1)) = PersonForm(
        name = name, role = Role.MAID, payType = PayType.MONTHLY, amountPaise = 6000_00L,
        unit = null, defaultQtyMilli = null, weeklyOffMask = 0, startDate = start,
        phone = null, photoUri = null, paidLeaveHalfDays = 0,
        cutPayForExtraLeave = true, payForOffDayWork = true, unmarkedCountsPresent = true,
    )

    private suspend fun bundle(id: String) = repo.current().byId(id)!!

    @Test
    fun noTapsMeansFullSalary() = runBlocking {
        val id = repo.addPerson(maid())
        assertEquals(6000_00L, bundle(id).computeForSettlement(nov).payablePaise)
    }

    @Test
    fun absentAndUndoRestoresExactly() = runBlocking {
        val id = repo.addPerson(maid())
        val undo = repo.setDay(id, nov.atDay(10), DayStatus.ABSENT)
        val b = bundle(id)
        assertEquals(DayStatus.ABSENT, b.dayEntry(nov.atDay(10))?.status)
        assertEquals(5800_00L, b.computeForSettlement(nov).payablePaise)
        undo()
        val after = bundle(id)
        assertNull(after.dayEntry(nov.atDay(10)))
        assertEquals(6000_00L, after.computeForSettlement(nov).payablePaise)
    }

    @Test
    fun confirmAllWritesPresentForAutoDays() = runBlocking {
        val a = repo.addPerson(maid("Sunita"))
        val b = repo.addPerson(maid("Rekha"))
        repo.setDay(b, nov.atDay(5), DayStatus.ABSENT)
        repo.confirmAll(nov.atDay(5))
        assertEquals(DayStatus.PRESENT, bundle(a).dayEntry(nov.atDay(5))?.status)
        assertEquals(DayStatus.ABSENT, bundle(b).dayEntry(nov.atDay(5))?.status)
    }

    @Test
    fun partialPaymentCarriesToNextMonth() = runBlocking {
        val id = repo.addPerson(maid())
        assertNotNull(repo.closeMonth(id, nov, 5000_00L, PayMode.CASH, today))
        val b = bundle(id)
        val s = b.settlementFor(nov)!!
        assertEquals(1000_00L, s.carryOutPaise)
        assertTrue(b.money.any { it.type == MoneyType.PAYMENT && it.settlementId == s.id && it.amountPaise == 5000_00L })
        val next = b.computeForSettlement(dec)
        assertEquals(1000_00L, next.carryInPaise)
        assertEquals(7000_00L, next.payablePaise)
    }

    @Test
    fun overpaymentReducesNextMonth() = runBlocking {
        val id = repo.addPerson(maid())
        repo.closeMonth(id, nov, 6500_00L, PayMode.UPI, today)
        assertEquals(5500_00L, bundle(id).computeForSettlement(dec).payablePaise)
    }

    @Test
    fun advanceRecoveredOnSettlement() = runBlocking {
        val id = repo.addPerson(maid())
        repo.addMoney(id, MoneyType.ADVANCE, 2000_00L, nov.atDay(3), null, RecoveryMode.FULL)
        val r = bundle(id).computeForSettlement(nov)
        assertEquals(4000_00L, r.payablePaise)
        repo.closeMonth(id, nov, r.payablePaise, PayMode.CASH, today)
        val b = bundle(id)
        assertEquals(2000_00L, b.recoveries.sumOf { it.amountPaise })
        assertEquals(6000_00L, b.computeForSettlement(dec).payablePaise)
    }

    @Test
    fun reopenKeepsEarlierPaymentAsPrior() = runBlocking {
        val id = repo.addPerson(maid())
        repo.closeMonth(id, nov, 6000_00L, PayMode.CASH, today)
        assertTrue(bundle(id).isClosed(nov))
        repo.reopenFrom(id, nov)
        assertFalse(bundle(id).isClosed(nov))
        repo.setDay(id, nov.atDay(12), DayStatus.ABSENT)
        val r = bundle(id).computeForSettlement(nov)
        assertEquals(6000_00L, r.priorPaymentsPaise)
        assertEquals(-200_00L, r.payablePaise)
    }

    @Test
    fun helperLeftGetsProratedFinalAndMovesToPast() = runBlocking {
        val id = repo.addPerson(maid())
        repo.setLeft(id, nov.atDay(10))
        val r = bundle(id).computeForSettlement(nov)
        assertEquals(2000_00L, r.payablePaise)
        repo.closeMonth(id, nov, 2000_00L, PayMode.CASH, today)
        val snap = repo.current()
        assertTrue(snap.past.any { it.id == id })
        assertFalse(snap.active.any { it.id == id })
    }

    @Test
    fun exportThenImportReproducesEveryRow() = runBlocking {
        val id = repo.addPerson(maid())
        repo.addPerson(maid("Rekha"))
        repo.setDay(id, nov.atDay(4), DayStatus.HALF_DAY, note = "Bimaar")
        repo.addMoney(id, MoneyType.ADVANCE, 1500_00L, nov.atDay(6), "Diwali", RecoveryMode.INSTALMENT, 500_00L)
        repo.closeMonth(id, nov, 5000_00L, PayMode.UPI, today)
        val before = repo.exportData()
        val json = BackupJson.encode(before, 1L)

        val fresh = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), KhataDb::class.java)
            .allowMainThreadQueries().build()
        val repo2 = Repository(fresh)
        repo2.importData(BackupJson.decode(json))
        val after = repo2.exportData()
        assertEquals(before.rowCount, after.rowCount)
        assertEquals(before.checksum(), after.checksum())
        fresh.close()
    }

    @Test
    fun deleteIsRefusedOnceSettled() = runBlocking {
        val id = repo.addPerson(maid())
        repo.closeMonth(id, nov, 6000_00L, PayMode.CASH, today)
        assertFalse(repo.deletePerson(id))
    }

    /** US-20: a second home keeps its own helpers; switching shows only that home's people. */
    @Test
    fun secondHomeKeepsItsOwnHelpers() = runBlocking {
        val sunita = repo.addPerson(maid("Sunita"))
        repo.setHouseholdName("Flat 402")
        val first = repo.current().household!!.id
        val parents = repo.addHousehold("Jaipur")
        var snap = repo.current()
        assertEquals(parents, snap.household!!.id)
        assertEquals(2, snap.homes.size)
        assertTrue(snap.all.isEmpty())
        val ramu = repo.addPerson(maid("Ramu"))
        assertEquals(listOf("Ramu"), repo.current().all.map { it.person.name })

        repo.showHousehold(first)
        snap = repo.current()
        assertEquals("Flat 402", snap.household!!.name)
        assertEquals(listOf(sunita), snap.all.map { it.id })
        assertNull(snap.byId(ramu))

        // A home with people can't be removed; an empty one can, and the other home is shown.
        assertFalse(repo.removeHousehold(parents))
        repo.showHousehold(parents)
        assertTrue(repo.deletePerson(ramu))
        assertTrue(repo.removeHousehold(parents))
        snap = repo.current()
        assertEquals(first, snap.household!!.id)
        assertEquals(1, snap.homes.size)
        assertFalse(repo.removeHousehold(first))

        // Both homes travel in one backup.
        repo.addHousehold("Jaipur again")
        repo.addPerson(maid("Kamla"))
        val back = BackupJson.decode(BackupJson.encode(repo.exportData(), 0L))
        assertEquals(3, back.households.size)
        assertEquals(setOf("Sunita", "Ramu", "Kamla"), back.persons.map { it.name }.toSet())
    }
}
