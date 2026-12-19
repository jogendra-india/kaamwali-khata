package com.kaamwalikhata.app.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface KhataDao {
    // Household
    // The home being shown is the one with isDefault set; the first home if none is.
    @Query("SELECT * FROM household WHERE deletedAt IS NULL ORDER BY isDefault DESC, createdAt LIMIT 1")
    suspend fun household(): HouseholdEntity?

    @Query("SELECT * FROM household WHERE deletedAt IS NULL ORDER BY isDefault DESC, createdAt LIMIT 1")
    fun householdFlow(): Flow<HouseholdEntity?>

    @Query("SELECT * FROM household WHERE deletedAt IS NULL ORDER BY createdAt")
    fun householdsFlow(): Flow<List<HouseholdEntity>>

    @Query("UPDATE household SET isDefault = (id = :id), updatedAt = :t WHERE deletedAt IS NULL AND isDefault != (id = :id)")
    suspend fun showHousehold(id: String, t: Long)

    @Query("SELECT COUNT(*) FROM person WHERE householdId = :id AND deletedAt IS NULL")
    suspend fun personCount(id: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHousehold(h: HouseholdEntity)

    // Person
    @Query("SELECT * FROM person WHERE deletedAt IS NULL ORDER BY sortOrder, name COLLATE NOCASE")
    fun personsFlow(): Flow<List<PersonEntity>>

    @Query("SELECT * FROM person WHERE deletedAt IS NULL ORDER BY sortOrder, name COLLATE NOCASE")
    suspend fun persons(): List<PersonEntity>

    @Query("SELECT * FROM person WHERE id = :id")
    suspend fun person(id: String): PersonEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPerson(p: PersonEntity)

    @Query("SELECT COALESCE(MAX(sortOrder), 0) FROM person")
    suspend fun maxSortOrder(): Int

    // Rate revisions
    @Query("SELECT * FROM rate_revision WHERE deletedAt IS NULL")
    fun ratesFlow(): Flow<List<RateRevisionEntity>>

    @Query("SELECT * FROM rate_revision WHERE personId = :personId AND effectiveFrom = :from LIMIT 1")
    suspend fun rateAt(personId: String, from: Int): RateRevisionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRate(r: RateRevisionEntity)

    // Day entries
    @Query("SELECT * FROM day_entry WHERE deletedAt IS NULL")
    fun daysFlow(): Flow<List<DayEntryEntity>>

    /** Includes soft-deleted rows, because (personId, date) is unique. */
    @Query("SELECT * FROM day_entry WHERE personId = :personId AND date = :date LIMIT 1")
    suspend fun dayRow(personId: String, date: Int): DayEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDay(d: DayEntryEntity)

    // Money
    @Query("SELECT * FROM money_entry WHERE deletedAt IS NULL")
    fun moneyFlow(): Flow<List<MoneyEntryEntity>>

    @Query("SELECT * FROM money_entry WHERE id = :id")
    suspend fun money(id: String): MoneyEntryEntity?

    @Query("SELECT * FROM money_entry WHERE settlementId = :settlementId AND deletedAt IS NULL")
    suspend fun paymentsOf(settlementId: String): List<MoneyEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMoney(m: MoneyEntryEntity)

    // Settlements
    @Query("SELECT * FROM settlement WHERE deletedAt IS NULL")
    fun settlementsFlow(): Flow<List<SettlementEntity>>

    @Query("SELECT * FROM settlement WHERE personId = :personId AND deletedAt IS NULL ORDER BY month")
    suspend fun settlementsOf(personId: String): List<SettlementEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSettlement(s: SettlementEntity)

    // Advance recoveries
    @Query("SELECT * FROM advance_recovery WHERE deletedAt IS NULL")
    fun recoveriesFlow(): Flow<List<AdvanceRecoveryEntity>>

    @Query("SELECT * FROM advance_recovery WHERE settlementId = :settlementId AND deletedAt IS NULL")
    suspend fun recoveriesOf(settlementId: String): List<AdvanceRecoveryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRecovery(r: AdvanceRecoveryEntity)

    // Snapshots for backup (all rows, deleted included)
    @Query("SELECT * FROM household") suspend fun allHouseholds(): List<HouseholdEntity>
    @Query("SELECT * FROM person") suspend fun allPersons(): List<PersonEntity>
    @Query("SELECT * FROM rate_revision") suspend fun allRates(): List<RateRevisionEntity>
    @Query("SELECT * FROM day_entry") suspend fun allDays(): List<DayEntryEntity>
    @Query("SELECT * FROM money_entry") suspend fun allMoney(): List<MoneyEntryEntity>
    @Query("SELECT * FROM settlement") suspend fun allSettlements(): List<SettlementEntity>
    @Query("SELECT * FROM advance_recovery") suspend fun allRecoveries(): List<AdvanceRecoveryEntity>

    @Insert suspend fun insertHouseholds(rows: List<HouseholdEntity>)
    @Insert suspend fun insertPersons(rows: List<PersonEntity>)
    @Insert suspend fun insertRates(rows: List<RateRevisionEntity>)
    @Insert suspend fun insertDays(rows: List<DayEntryEntity>)
    @Insert suspend fun insertMoney(rows: List<MoneyEntryEntity>)
    @Insert suspend fun insertSettlements(rows: List<SettlementEntity>)
    @Insert suspend fun insertRecoveries(rows: List<AdvanceRecoveryEntity>)

    @Query("DELETE FROM household") suspend fun clearHouseholds()
    @Query("DELETE FROM person") suspend fun clearPersons()
    @Query("DELETE FROM rate_revision") suspend fun clearRates()
    @Query("DELETE FROM day_entry") suspend fun clearDays()
    @Query("DELETE FROM money_entry") suspend fun clearMoney()
    @Query("DELETE FROM settlement") suspend fun clearSettlements()
    @Query("DELETE FROM advance_recovery") suspend fun clearRecoveries()

    @Update suspend fun updatePerson(p: PersonEntity)
}

@Database(
    entities = [
        HouseholdEntity::class, PersonEntity::class, RateRevisionEntity::class, DayEntryEntity::class,
        MoneyEntryEntity::class, SettlementEntity::class, AdvanceRecoveryEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class KhataDb : RoomDatabase() {
    abstract fun dao(): KhataDao

    companion object {
        const val NAME = "kaamwali-khata.db"

        fun build(context: Context): KhataDb =
            Room.databaseBuilder(context, KhataDb::class.java, NAME).addMigrations(*MIGRATIONS).build()

        /** 1 to 2: a helper's UPI ID, for paying from the Pay screen. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `person` ADD COLUMN `upiId` TEXT")
            }
        }

        val MIGRATIONS = arrayOf(MIGRATION_1_2)
    }
}
