package com.kaamwalikhata.app.data

import androidx.room.withTransaction
import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.MoneyType
import com.kaamwalikhata.payroll.PayType
import com.kaamwalikhata.payroll.RecoveryMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.YearMonth

/** Restores the state before a change (snackbar Undo). */
typealias Undo = suspend () -> kotlin.Unit

/** Input from the add or edit form (S4). */
data class PersonForm(
    val name: String,
    val role: Role,
    val payType: PayType,
    val amountPaise: Long,
    val unit: QtyUnit?,
    val defaultQtyMilli: Int?,
    val weeklyOffMask: Int,
    val startDate: LocalDate,
    val phone: String?,
    val photoUri: String?,
    val paidLeaveHalfDays: Int,
    val cutPayForExtraLeave: Boolean,
    val payForOffDayWork: Boolean,
    val unmarkedCountsPresent: Boolean,
    val upiId: String? = null,
)

class Repository(private val db: KhataDb) {
    private val dao = db.dao()

    private fun now() = System.currentTimeMillis()

    @Suppress("UNCHECKED_CAST")
    val snapshot: Flow<Snapshot> = combine(
        listOf(
            dao.householdFlow(), dao.personsFlow(), dao.ratesFlow(), dao.daysFlow(),
            dao.moneyFlow(), dao.settlementsFlow(), dao.recoveriesFlow(),
        )
    ) { arr ->
        val household = arr[0] as HouseholdEntity?
        val persons = arr[1] as List<PersonEntity>
        val rates = (arr[2] as List<RateRevisionEntity>).groupBy { it.personId }
        val days = (arr[3] as List<DayEntryEntity>).groupBy { it.personId }
        val money = (arr[4] as List<MoneyEntryEntity>).groupBy { it.personId }
        val settlements = (arr[5] as List<SettlementEntity>).groupBy { it.personId }
        val settlementOwner = (arr[5] as List<SettlementEntity>).associate { it.id to it.personId }
        val recoveries = (arr[6] as List<AdvanceRecoveryEntity>).groupBy { settlementOwner[it.settlementId] }
        Snapshot(
            household,
            persons.map {
                PersonBundle(
                    it,
                    rates[it.id].orEmpty(),
                    days[it.id].orEmpty(),
                    money[it.id].orEmpty(),
                    settlements[it.id].orEmpty(),
                    recoveries[it.id].orEmpty(),
                )
            },
        )
    }

    suspend fun current(): Snapshot = snapshot.first()

    suspend fun householdId(): String {
        dao.household()?.let { return it.id }
        val h = HouseholdEntity(newId(), now(), now())
        dao.upsertHousehold(h)
        return h.id
    }

    suspend fun setHouseholdName(name: String?) {
        val id = householdId()
        val h = dao.household() ?: return
        dao.upsertHousehold(h.copy(id = id, name = name?.trim()?.ifBlank { null }, updatedAt = now()))
    }

    // ---------- People ----------

    suspend fun addPerson(form: PersonForm): String {
        val hid = householdId()
        val t = now()
        val p = PersonEntity(
            id = newId(), householdId = hid, createdAt = t, updatedAt = t,
            name = form.name.trim(), role = form.role, payType = form.payType,
            unit = if (form.payType == PayType.PER_UNIT) form.unit else null,
            defaultQtyMilli = if (form.payType == PayType.PER_UNIT) form.defaultQtyMilli else null,
            weeklyOffMask = form.weeklyOffMask,
            paidLeaveHalfDays = form.paidLeaveHalfDays,
            cutPayForExtraLeave = form.cutPayForExtraLeave,
            payForOffDayWork = form.payForOffDayWork,
            unmarkedCountsPresent = form.payType != PayType.DAILY || form.unmarkedCountsPresent,
            startDate = form.startDate.toDay(),
            phone = form.phone?.ifBlank { null },
            photoUri = form.photoUri,
            upiId = form.upiId?.ifBlank { null },
            sortOrder = dao.maxSortOrder() + 1,
        )
        db.withTransaction {
            dao.upsertPerson(p)
            dao.upsertRate(RateRevisionEntity(newId(), hid, t, t, null, p.id, p.startDate, form.amountPaise))
        }
        return p.id
    }

    /** Saves an edit. A changed amount writes a rate revision from [rateFrom] (F9). */
    suspend fun editPerson(id: String, form: PersonForm, rateFrom: LocalDate?) {
        val old = dao.person(id) ?: return
        val t = now()
        db.withTransaction {
            dao.upsertPerson(
                old.copy(
                    updatedAt = t,
                    name = form.name.trim(), role = form.role, payType = form.payType,
                    unit = if (form.payType == PayType.PER_UNIT) form.unit else null,
                    defaultQtyMilli = if (form.payType == PayType.PER_UNIT) form.defaultQtyMilli else null,
                    weeklyOffMask = form.weeklyOffMask,
                    paidLeaveHalfDays = form.paidLeaveHalfDays,
                    cutPayForExtraLeave = form.cutPayForExtraLeave,
                    payForOffDayWork = form.payForOffDayWork,
                    unmarkedCountsPresent = form.payType != PayType.DAILY || form.unmarkedCountsPresent,
                    startDate = form.startDate.toDay(),
                    phone = form.phone?.ifBlank { null },
                    photoUri = form.photoUri,
                    upiId = form.upiId?.ifBlank { null },
                )
            )
            if (rateFrom != null) {
                val from = maxOf(rateFrom, form.startDate).toDay()
                val existing = dao.rateAt(id, from)
                dao.upsertRate(
                    existing?.copy(amountPaise = form.amountPaise, updatedAt = t, deletedAt = null)
                        ?: RateRevisionEntity(newId(), old.householdId, t, t, null, id, from, form.amountPaise)
                )
            }
        }
    }

    suspend fun setLeft(id: String, lastDay: LocalDate?) {
        val p = dao.person(id) ?: return
        dao.upsertPerson(p.copy(endDate = lastDay?.toDay(), archived = false, updatedAt = now()))
    }

    suspend fun archive(id: String) {
        val p = dao.person(id) ?: return
        dao.upsertPerson(p.copy(archived = true, updatedAt = now()))
    }

    suspend fun restorePerson(id: String) {
        val p = dao.person(id) ?: return
        dao.upsertPerson(p.copy(endDate = null, archived = false, updatedAt = now()))
    }

    /** Soft delete; only allowed when the person has no settled month (R13). */
    suspend fun deletePerson(id: String): Boolean {
        if (dao.settlementsOf(id).isNotEmpty()) return false
        val p = dao.person(id) ?: return false
        dao.upsertPerson(p.copy(deletedAt = now(), updatedAt = now()))
        return true
    }

    suspend fun moveTo(ids: List<String>) {
        val t = now()
        ids.forEachIndexed { i, id -> dao.person(id)?.let { dao.upsertPerson(it.copy(sortOrder = i, updatedAt = t)) } }
    }

    // ---------- Days ----------

    /**
     * Writes one day. [status] null resets the day to its default (R1).
     * [qtyMilli], [extraPaise] and [note] null keep what is stored.
     */
    suspend fun setDay(
        personId: String,
        date: LocalDate,
        status: DayStatus?,
        qtyMilli: Int? = null,
        extraPaise: Long? = null,
        note: String? = null,
    ): Undo {
        val prev = dao.dayRow(personId, date.toDay())
        val t = now()
        if (status == null) {
            if (prev != null && prev.deletedAt == null) dao.upsertDay(prev.copy(deletedAt = t, updatedAt = t))
        } else {
            val live = prev?.takeIf { it.deletedAt == null }
            val row = (prev ?: DayEntryEntity(newId(), householdId(), t, t, null, personId, date.toDay(), status))
                .copy(
                    deletedAt = null,
                    updatedAt = t,
                    status = status,
                    qtyMilli = qtyMilli ?: if (status == DayStatus.ABSENT) 0 else live?.qtyMilli,
                    extraPaise = extraPaise ?: live?.extraPaise ?: 0,
                    note = note ?: live?.note,
                )
            dao.upsertDay(row)
        }
        return {
            if (prev == null) {
                dao.dayRow(personId, date.toDay())?.let { dao.upsertDay(it.copy(deletedAt = now(), updatedAt = now())) }
            } else {
                dao.upsertDay(prev.copy(updatedAt = now()))
            }
        }
    }

    /** "Sab aaye": confirms every automatic entry on [date] as present (F2, AC-11). */
    suspend fun confirmAll(date: LocalDate): Undo {
        val snap = current()
        val undos = ArrayList<Undo>()
        db.withTransaction {
            for (b in snap.onDate(date)) {
                if (!b.isScheduled(date) || b.dayEntry(date) != null) continue
                undos += setDay(b.id, date, DayStatus.PRESENT, if (b.isVendor) b.person.defaultQtyMilli else null)
            }
        }
        return { db.withTransaction { undos.forEach { it() } } }
    }

    // ---------- Money ----------

    suspend fun addMoney(
        personId: String,
        type: MoneyType,
        amountPaise: Long,
        date: LocalDate,
        note: String?,
        recoveryMode: RecoveryMode? = null,
        instalmentPaise: Long? = null,
        mode: PayMode? = null,
    ): Undo {
        val t = now()
        val m = MoneyEntryEntity(
            newId(), householdId(), t, t, null, personId, date.toDay(), type, amountPaise,
            mode = mode,
            recoveryMode = if (type == MoneyType.ADVANCE) (recoveryMode ?: RecoveryMode.FULL) else null,
            instalmentPaise = if (type == MoneyType.ADVANCE && recoveryMode == RecoveryMode.INSTALMENT) instalmentPaise else null,
            note = note?.ifBlank { null },
        )
        dao.upsertMoney(m)
        return { dao.upsertMoney(m.copy(deletedAt = now(), updatedAt = now())) }
    }

    suspend fun deleteMoney(id: String): Undo {
        val m = dao.money(id) ?: return {}
        dao.upsertMoney(m.copy(deletedAt = now(), updatedAt = now()))
        return { dao.upsertMoney(m.copy(updatedAt = now())) }
    }

    // ---------- Settlement ----------

    /** Closes a month in one transaction (R10, AC-14). Returns the settlement id. */
    suspend fun closeMonth(personId: String, month: YearMonth, paidPaise: Long, mode: PayMode, today: LocalDate): String? {
        // Read outside the transaction: Room flows must not be collected inside one.
        val b = current().byId(personId) ?: return null
        b.settlementFor(month)?.let { return it.id }
        val r = b.computeForSettlement(month)
        return db.withTransaction {
            val t = now()
            val hid = b.person.householdId
            val sid = newId()
            val s = SettlementEntity(
                id = sid, householdId = hid, createdAt = t, updatedAt = t, personId = personId,
                month = month.toInt(),
                baseEarnedPaise = r.basePaise, leaveDeductionPaise = r.leaveDeductionPaise,
                offDayPayPaise = r.offDayPayPaise, extrasPaise = r.extrasPaise, bonusPaise = r.bonusPaise,
                carryInPaise = r.carryInPaise, advanceRecoveredPaise = r.recoveryPaise,
                priorPaymentsPaise = r.priorPaymentsPaise, payablePaise = r.payablePaise,
                paidPaise = paidPaise, carryOutPaise = r.payablePaise - paidPaise,
                daysWorkedHalf = r.daysWorkedHalf, leaveUsedHalf = r.leaveUsedHalf, leaveCutHalf = r.leaveCutHalf,
                closedAt = t, mode = mode, advancePendingPaise = r.advanceOutstandingAfterPaise,
            )
            dao.upsertSettlement(s)
            if (paidPaise > 0) {
                // Dated inside the settled month so that a reopen keeps it in that month (R12).
                val date = minOf(today, month.atEndOfMonth()).toDay()
                dao.upsertMoney(
                    MoneyEntryEntity(newId(), hid, t, t, null, personId, date, MoneyType.PAYMENT, paidPaise, mode = mode, settlementId = sid)
                )
            }
            for (take in r.recoveries) {
                dao.upsertRecovery(AdvanceRecoveryEntity(newId(), hid, t, t, null, sid, take.advanceId, take.amountPaise))
            }
            if (r.isFinal) dao.person(personId)?.let { dao.upsertPerson(it.copy(archived = true, updatedAt = t)) }
            sid
        }
    }

    /** Reopens [month] and every later closed month of the person (R12). */
    suspend fun reopenFrom(personId: String, month: YearMonth) {
        db.withTransaction {
            val t = now()
            for (s in dao.settlementsOf(personId).filter { it.month >= month.toInt() }) {
                dao.upsertSettlement(s.copy(deletedAt = t, updatedAt = t))
                dao.recoveriesOf(s.id).forEach { dao.upsertRecovery(it.copy(deletedAt = t, updatedAt = t)) }
                dao.paymentsOf(s.id).forEach { dao.upsertMoney(it.copy(settlementId = null, updatedAt = t)) }
            }
            dao.person(personId)?.let { if (it.archived) dao.upsertPerson(it.copy(archived = false, updatedAt = t)) }
        }
    }

    // ---------- Backup ----------

    suspend fun wipeAll() {
        db.withTransaction {
            dao.clearRecoveries(); dao.clearSettlements(); dao.clearMoney(); dao.clearDays()
            dao.clearRates(); dao.clearPersons(); dao.clearHouseholds()
        }
    }

    suspend fun exportData(): BackupData = BackupData(
        dao.allHouseholds(), dao.allPersons(), dao.allRates(), dao.allDays(),
        dao.allMoney(), dao.allSettlements(), dao.allRecoveries(),
    )

    suspend fun importData(data: BackupData) {
        db.withTransaction {
            dao.clearRecoveries(); dao.clearSettlements(); dao.clearMoney(); dao.clearDays()
            dao.clearRates(); dao.clearPersons(); dao.clearHouseholds()
            dao.insertHouseholds(data.households)
            dao.insertPersons(data.persons)
            dao.insertRates(data.rates)
            dao.insertDays(data.days)
            dao.insertMoney(data.money)
            dao.insertSettlements(data.settlements)
            dao.insertRecoveries(data.recoveries)
        }
    }
}
