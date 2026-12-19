package com.kaamwalikhata.app

import android.app.Application
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaamwalikhata.app.data.KhataDb
import com.kaamwalikhata.app.data.PayMode
import com.kaamwalikhata.app.data.PersonForm
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Repository
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.app.notify.Reminders
import com.kaamwalikhata.app.ui.RowStatus
import com.kaamwalikhata.app.ui.daysText
import com.kaamwalikhata.app.ui.maths
import com.kaamwalikhata.app.ui.monthRows
import com.kaamwalikhata.app.ui.monthSoFar
import com.kaamwalikhata.app.ui.monthSummary
import com.kaamwalikhata.app.ui.monthTotals
import com.kaamwalikhata.app.ui.qtyWithUnit
import com.kaamwalikhata.app.ui.slipText
import com.kaamwalikhata.app.ui.unitWord
import com.kaamwalikhata.app.widget.widgetModel
import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.PayType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** The words and amounts people read and share: units, days, the month list, the slip. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class TextsTest {
    private lateinit var db: KhataDb
    private lateinit var repo: Repository
    private val app: Context get() = ApplicationProvider.getApplicationContext()
    private val en: Context get() = Reminders.withLanguage(app, "en")
    private val hi: Context get() = Reminders.withLanguage(app, "hi")

    private val nov = YearMonth.of(2026, 11)
    private val dec = YearMonth.of(2026, 12)
    private val today = LocalDate.of(2026, 12, 18)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(app, KhataDb::class.java).allowMainThreadQueries().build()
        repo = Repository(db)
    }

    @After
    fun tearDown() = db.close()

    private fun form(name: String, role: Role, pay: PayType, paise: Long, unit: QtyUnit? = null) = PersonForm(
        name = name, role = role, payType = pay, amountPaise = paise,
        unit = unit, defaultQtyMilli = unit?.let { 1000 }, weeklyOffMask = 0, startDate = nov.atDay(1),
        phone = null, photoUri = null, paidLeaveHalfDays = 0,
        cutPayForExtraLeave = true, payForOffDayWork = true, unmarkedCountsPresent = true,
    )

    @Test
    fun quantitiesUseTheRightWord() {
        assertEquals("1 litre", en.qtyWithUnit(1000, QtyUnit.LITRE))
        assertEquals("19 litres", en.qtyWithUnit(19_000, QtyUnit.LITRE))
        assertEquals("0.5 litres · 1 packet", en.qtyWithUnit(500, QtyUnit.HALF_LITRE_PACKET))
        assertEquals("1.5 litres · 3 packets", en.qtyWithUnit(1500, QtyUnit.HALF_LITRE_PACKET))
        assertEquals("3 cans", en.qtyWithUnit(3000, QtyUnit.CAN))
        assertEquals("1 piece", en.qtyWithUnit(1000, QtyUnit.PIECE))
        assertEquals("2.5 kg", en.qtyWithUnit(2500, QtyUnit.KG))
        assertEquals("19 लीटर", hi.qtyWithUnit(19_000, QtyUnit.LITRE))
        assertEquals("1.5 लीटर · 3 पैकेट", hi.qtyWithUnit(1500, QtyUnit.HALF_LITRE_PACKET))
        assertEquals("litre", en.unitWord(1000, QtyUnit.LITRE))
        assertEquals("litres", en.unitWord(2000, QtyUnit.LITRE))
        assertEquals("litres", en.unitWord(1500, QtyUnit.HALF_LITRE_PACKET))
    }

    @Test
    fun daysUseTheRightWord() {
        assertEquals("1 day", en.daysText(2))
        assertEquals("1.5 days", en.daysText(3))
        assertEquals("20 days", en.daysText(40))
        assertEquals("1 दिन", hi.daysText(2))
    }

    @Test
    fun reminderNamesNeverDropPeopleSilently() {
        assertEquals("Neha and Raju", Reminders.names(en, listOf("Neha", "Raju")))
        assertEquals("Neha, Raju and Milkman", Reminders.names(en, listOf("Neha", "Raju", "Milkman")))
        assertEquals("Neha, Raju, Milkman and 2 more", Reminders.names(en, listOf("Neha", "Raju", "Milkman", "Asha", "Ravi")))
    }

    @Test
    fun monthListNeverShowsAnAdvanceAsDue() = runBlocking {
        val sunita = repo.addPerson(form("Sunita", Role.MAID, PayType.MONTHLY, 6000_00))
        val lakshmi = repo.addPerson(form("Lakshmi", Role.COOK, PayType.MONTHLY, 4500_00))
        // Sunita was paid exactly for November; Lakshmi was handed ₹9,000 more than her pay, which counts against December.
        repo.closeMonth(sunita, nov, repo.current().byId(sunita)!!.computeForSettlement(nov).payablePaise, PayMode.UPI, today)
        repo.closeMonth(lakshmi, nov, repo.current().byId(lakshmi)!!.computeForSettlement(nov).payablePaise + 9000_00, PayMode.UPI, today)
        val snap = repo.current()
        val rows = monthRows(snap, dec, today)
        val lr = rows.single { it.b.id == lakshmi }
        assertEquals(RowStatus.OWES, lr.status)
        assertTrue(lr.shownPaise > 0)
        val totals = monthTotals(rows)
        // Only Sunita's live pay is pending; Lakshmi's negative amount doesn't reduce it.
        assertEquals(rows.single { it.b.id == sunita }.amountPaise, totals.pendingPaise)
        assertEquals(0L, totals.paidPaise)
        assertEquals(totals.totalPaise, monthSoFar(snap, dec, today))
        val text = monthSummary(en, dec, rows, totals.totalPaise)
        assertTrue(text, text.contains("Lakshmi: ₹") && text.contains("Owes you"))
        assertFalse(text, text.contains("−"))
        assertClean(text)
        assertClean(monthSummary(hi, dec, rows, totals.totalPaise))
        // November: Sunita settled, Lakshmi's extra carried; the paid total is exactly what was handed over.
        val novRows = monthRows(snap, nov, today)
        assertEquals(RowStatus.POORA, novRows.single { it.b.id == sunita }.status)
        assertEquals(RowStatus.AAGE, novRows.single { it.b.id == lakshmi }.status)
        assertEquals(6000_00L + 4500_00L + 9000_00L, monthTotals(novRows).paidPaise)
    }

    @Test
    fun milkSlipCountsPacketsInLitres() = runBlocking {
        val milk = repo.addPerson(form("Milkman", Role.MILK, PayType.PER_UNIT, 64_00, QtyUnit.HALF_LITRE_PACKET))
        repo.setDay(milk, nov.atDay(3), DayStatus.PRESENT, qtyMilli = 1500)
        val b = repo.current().byId(milk)!!
        val text = slipText(en, b, nov, "Sharma family")
        assertTrue(text, text.contains("litres · ") && text.contains("packets"))
        assertFalse(text, text.contains("½ litre packet"))
        assertClean(text)
        assertClean(slipText(hi, b, nov, "शर्मा परिवार"))
        assertTrue(maths(en, b, b.computeForSettlement(nov), nov).contains("₹64 / litre"))
    }

    @Test
    fun dailyMathsSaysDayOnce() = runBlocking {
        val id = repo.addPerson(form("Ravi", Role.CLEANER, PayType.DAILY, 500_00))
        val b = repo.current().byId(id)!!
        val m = maths(en, b, b.computeForSettlement(nov), nov)
        assertEquals("30 days at ₹500 a day", m)
    }

    /** No empty brackets, no escaped HTML, no word written twice in a row. */
    private fun assertClean(text: String) {
        assertFalse(text, Regex("\\(\\s*\\)").containsMatchIn(text))
        assertFalse(text, text.contains("&amp;") || text.contains("&lt;"))
        val words = text.split(Regex("[\\s,.;:!?।*_]+")).filter { it.any(Char::isLetter) }
        val twice = words.zipWithNext().firstOrNull { (a, b) -> a.equals(b, ignoreCase = true) }
        assertTrue("\"${twice?.first}\" twice in:\n$text", twice == null)
    }

    @Test
    fun widgetShowsTodayAndOffersEveryoneCameOnlyWhileSomeoneIsUnconfirmed() = runBlocking {
        val sunita = repo.addPerson(form("Sunita", Role.MAID, PayType.MONTHLY, 6000_00))
        repo.addPerson(form("Milkman", Role.MILK, PayType.PER_UNIT, 64_00, QtyUnit.LITRE))
        repo.setDay(sunita, today, DayStatus.ABSENT)
        var w = widgetModel(en, repo.current(), today)
        assertEquals(listOf("Sunita" to "Didn’t come", "Milkman" to "1 litre"), w.rows.map { it.name to it.status })
        assertTrue(w.anyAuto)
        assertTrue(w.title, w.title.startsWith("Today, "))
        repo.confirmAll(today)
        w = widgetModel(en, repo.current(), today)
        assertFalse(w.anyAuto)
        assertEquals(en.getString(R.string.n_done), w.doneText)
        val h = widgetModel(hi, repo.current(), today)
        assertTrue(h.title, h.title.startsWith("आज, "))
        (w.rows + h.rows).forEach { assertFalse(it.status, it.status.contains("()")) }
    }
}
