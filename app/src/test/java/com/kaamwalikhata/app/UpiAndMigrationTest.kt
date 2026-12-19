package com.kaamwalikhata.app

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaamwalikhata.app.data.BackupJson
import com.kaamwalikhata.app.data.KhataDb
import com.kaamwalikhata.app.data.PersonForm
import com.kaamwalikhata.app.data.Repository
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.app.ui.Upi
import com.kaamwalikhata.payroll.PayType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate

/** The helper's UPI ID: the pay link, the form check, the backup and the 1 to 2 database upgrade. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], application = Application::class)
class UpiAndMigrationTest {
    private val app: Application = ApplicationProvider.getApplicationContext()

    private fun maid(upi: String?) = PersonForm(
        name = "Sunita Devi", role = Role.MAID, payType = PayType.MONTHLY, amountPaise = 6000_00L,
        unit = null, defaultQtyMilli = null, weeklyOffMask = 0, startDate = LocalDate.of(2026, 11, 1),
        phone = null, photoUri = null, paidLeaveHalfDays = 0,
        cutPayForExtraLeave = true, payForOffDayWork = true, unmarkedCountsPresent = true, upiId = upi,
    )

    @Test
    fun payLinkCarriesPayeeAmountAndRupees() {
        val link = Upi.link("sunita@okaxis", "Sunita Devi", 6250_50L, "Pay for December 2026")
        assertEquals("upi://pay?pa=sunita%40okaxis&pn=Sunita%20Devi&am=6250.50&cu=INR&tn=Pay%20for%20December%202026", link)
        assertTrue(Upi.link("a@b", "सुनीता", 100_00L, "x").contains("am=100.00"))
    }

    @Test
    fun onlyRealUpiIdsPass() {
        assertEquals("sunita.d@okhdfcbank", Upi.normalise("  sunita.d@okhdfcbank "))
        assertEquals("9876543210@ybl", Upi.normalise("9876543210@ybl"))
        assertNull(Upi.normalise("sunita"))
        assertNull(Upi.normalise("@ybl"))
        assertNull(Upi.normalise("sunita@"))
        assertNull(Upi.normalise("su nita@ybl"))
    }

    @Test
    fun upiIdIsSavedEditedAndKeptInTheBackup() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(app, KhataDb::class.java).allowMainThreadQueries().build()
        val repo = Repository(db)
        val id = repo.addPerson(maid("sunita@okaxis"))
        assertEquals("sunita@okaxis", repo.current().byId(id)!!.person.upiId)
        repo.editPerson(id, maid(""), null)
        assertNull(repo.current().byId(id)!!.person.upiId)
        repo.editPerson(id, maid("sunita@ybl"), null)
        val back = BackupJson.decode(BackupJson.encode(repo.exportData(), 0L))
        assertEquals("sunita@ybl", back.persons.single().upiId)
        db.close()
    }

    /** A phone on the earlier version keeps every helper after the update, with no UPI ID yet. */
    @Test
    fun versionOneDatabaseUpgradesWithoutLosingData() = runBlocking {
        val name = "upgrade-test.db"
        app.deleteDatabase(name)
        // Make a current database with one helper, then turn its person table back into the version 1 shape.
        Room.databaseBuilder(app, KhataDb::class.java, name).allowMainThreadQueries().build().also { db ->
            Repository(db).addPerson(maid(null))
            db.close()
        }
        val file = app.getDatabasePath(name)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { raw ->
            val sql = raw.rawQuery("SELECT sql FROM sqlite_master WHERE type='table' AND name='person'", null)
                .use { it.moveToFirst(); it.getString(0) }
            assertTrue(sql, sql.contains(", `upiId` TEXT"))
            val indexes = raw.rawQuery("SELECT sql FROM sqlite_master WHERE type='index' AND tbl_name='person' AND sql IS NOT NULL", null)
                .use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
            val cols = raw.rawQuery("PRAGMA table_info(`person`)", null)
                .use { c -> buildList { while (c.moveToNext()) add(c.getString(1)) } }
                .filter { it != "upiId" }
                .joinToString(", ") { "`$it`" }
            raw.execSQL("ALTER TABLE `person` RENAME TO `person_new`")
            raw.execSQL(sql.replace(", `upiId` TEXT", ""))
            raw.execSQL("INSERT INTO `person` ($cols) SELECT $cols FROM `person_new`")
            raw.execSQL("DROP TABLE `person_new`")
            indexes.forEach { raw.execSQL(it.replace("CREATE INDEX", "CREATE INDEX IF NOT EXISTS")) }
            raw.version = 1
        }
        val upgraded = Room.databaseBuilder(app, KhataDb::class.java, name)
            .addMigrations(*KhataDb.MIGRATIONS).allowMainThreadQueries().build()
        val people = Repository(upgraded).current().all
        assertEquals(listOf("Sunita Devi"), people.map { it.person.name })
        assertNull(people.single().person.upiId)
        assertEquals(6000_00L, people.single().rates.single().amountPaise)
        upgraded.close()
        app.deleteDatabase(name)
        Unit
    }
}
