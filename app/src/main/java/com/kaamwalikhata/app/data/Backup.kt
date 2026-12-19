package com.kaamwalikhata.app.data

import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.MoneyType
import com.kaamwalikhata.payroll.PayType
import com.kaamwalikhata.payroll.RecoveryMode
import org.json.JSONArray
import org.json.JSONObject

/** All rows of the seven tables (spec 2.10, manual export). */
data class BackupData(
    val households: List<HouseholdEntity>,
    val persons: List<PersonEntity>,
    val rates: List<RateRevisionEntity>,
    val days: List<DayEntryEntity>,
    val money: List<MoneyEntryEntity>,
    val settlements: List<SettlementEntity>,
    val recoveries: List<AdvanceRecoveryEntity>,
) {
    val rowCount: Int
        get() = households.size + persons.size + rates.size + days.size + money.size + settlements.size + recoveries.size

    /** Order-independent checksum over every row, used to compare an export with an import (AC-21). */
    fun checksum(): Long {
        var sum = 0L
        listOf(households, persons, rates, days, money, settlements, recoveries).forEach { list ->
            list.forEach { sum += it.hashCode().toLong() }
        }
        return sum
    }
}

class BackupFormatException(message: String) : Exception(message)

object BackupJson {
    const val SCHEMA_VERSION = 1

    fun encode(d: BackupData, exportedAt: Long): String {
        val o = JSONObject()
        o.put("app", "kaamwali-khata")
        o.put("schemaVersion", SCHEMA_VERSION)
        o.put("exportedAt", exportedAt)
        o.put("household", JSONArray(d.households.map { h ->
            base(h.id, h.createdAt, h.updatedAt, h.deletedAt).apply {
                putOpt("name", h.name); put("isDefault", h.isDefault)
            }
        }))
        o.put("person", JSONArray(d.persons.map { p ->
            row(p.id, p.householdId, p.createdAt, p.updatedAt, p.deletedAt).apply {
                put("name", p.name); put("role", p.role.name); put("payType", p.payType.name)
                putOpt("unit", p.unit?.name); putOpt("defaultQtyMilli", p.defaultQtyMilli)
                put("weeklyOffMask", p.weeklyOffMask); put("paidLeaveHalfDays", p.paidLeaveHalfDays)
                put("cutPayForExtraLeave", p.cutPayForExtraLeave); put("payForOffDayWork", p.payForOffDayWork)
                put("unmarkedCountsPresent", p.unmarkedCountsPresent); put("startDate", p.startDate)
                putOpt("endDate", p.endDate); put("archived", p.archived); putOpt("phone", p.phone)
                putOpt("photoUri", p.photoUri); put("sortOrder", p.sortOrder); putOpt("note", p.note)
                putOpt("upiId", p.upiId)
            }
        }))
        o.put("rateRevision", JSONArray(d.rates.map { r ->
            row(r.id, r.householdId, r.createdAt, r.updatedAt, r.deletedAt).apply {
                put("personId", r.personId); put("effectiveFrom", r.effectiveFrom); put("amountPaise", r.amountPaise)
            }
        }))
        o.put("dayEntry", JSONArray(d.days.map { e ->
            row(e.id, e.householdId, e.createdAt, e.updatedAt, e.deletedAt).apply {
                put("personId", e.personId); put("date", e.date); put("status", e.status.name)
                putOpt("qtyMilli", e.qtyMilli); put("extraPaise", e.extraPaise); putOpt("note", e.note)
            }
        }))
        o.put("moneyEntry", JSONArray(d.money.map { m ->
            row(m.id, m.householdId, m.createdAt, m.updatedAt, m.deletedAt).apply {
                put("personId", m.personId); put("date", m.date); put("type", m.type.name)
                put("amountPaise", m.amountPaise); putOpt("mode", m.mode?.name)
                putOpt("recoveryMode", m.recoveryMode?.name); putOpt("instalmentPaise", m.instalmentPaise)
                putOpt("settlementId", m.settlementId); putOpt("note", m.note)
            }
        }))
        o.put("settlement", JSONArray(d.settlements.map { s ->
            row(s.id, s.householdId, s.createdAt, s.updatedAt, s.deletedAt).apply {
                put("personId", s.personId); put("month", s.month)
                put("baseEarnedPaise", s.baseEarnedPaise); put("leaveDeductionPaise", s.leaveDeductionPaise)
                put("offDayPayPaise", s.offDayPayPaise); put("extrasPaise", s.extrasPaise); put("bonusPaise", s.bonusPaise)
                put("carryInPaise", s.carryInPaise); put("advanceRecoveredPaise", s.advanceRecoveredPaise)
                put("priorPaymentsPaise", s.priorPaymentsPaise); put("payablePaise", s.payablePaise)
                put("paidPaise", s.paidPaise); put("carryOutPaise", s.carryOutPaise)
                put("daysWorkedHalf", s.daysWorkedHalf); put("leaveUsedHalf", s.leaveUsedHalf)
                put("leaveCutHalf", s.leaveCutHalf); put("closedAt", s.closedAt); putOpt("mode", s.mode?.name)
                put("advancePendingPaise", s.advancePendingPaise)
            }
        }))
        o.put("advanceRecovery", JSONArray(d.recoveries.map { r ->
            row(r.id, r.householdId, r.createdAt, r.updatedAt, r.deletedAt).apply {
                put("settlementId", r.settlementId); put("advanceId", r.advanceId); put("amountPaise", r.amountPaise)
            }
        }))
        return o.toString(1)
    }

    fun decode(text: String): BackupData {
        val o = try {
            JSONObject(text)
        } catch (e: Exception) {
            throw BackupFormatException("not json")
        }
        if (o.optString("app") != "kaamwali-khata") throw BackupFormatException("not a Kaamwali Khata backup")
        val v = o.optInt("schemaVersion", -1)
        if (v < 1 || v > SCHEMA_VERSION) throw BackupFormatException("schema $v")
        return BackupData(
            households = list(o, "household") {
                HouseholdEntity(it.getString("id"), it.getLong("createdAt"), it.getLong("updatedAt"), it.optLongOrNull("deletedAt"),
                    it.optStringOrNull("name"), it.optBoolean("isDefault", true))
            },
            persons = list(o, "person") {
                PersonEntity(
                    id = it.getString("id"), householdId = it.getString("householdId"),
                    createdAt = it.getLong("createdAt"), updatedAt = it.getLong("updatedAt"), deletedAt = it.optLongOrNull("deletedAt"),
                    name = it.getString("name"), role = Role.valueOf(it.getString("role")),
                    payType = PayType.valueOf(it.getString("payType")),
                    unit = it.optStringOrNull("unit")?.let { u -> QtyUnit.valueOf(u) },
                    defaultQtyMilli = it.optIntOrNull("defaultQtyMilli"),
                    weeklyOffMask = it.getInt("weeklyOffMask"), paidLeaveHalfDays = it.getInt("paidLeaveHalfDays"),
                    cutPayForExtraLeave = it.getBoolean("cutPayForExtraLeave"), payForOffDayWork = it.getBoolean("payForOffDayWork"),
                    unmarkedCountsPresent = it.getBoolean("unmarkedCountsPresent"), startDate = it.getInt("startDate"),
                    endDate = it.optIntOrNull("endDate"), archived = it.getBoolean("archived"),
                    phone = it.optStringOrNull("phone"), photoUri = it.optStringOrNull("photoUri"),
                    sortOrder = it.optInt("sortOrder", 0), note = it.optStringOrNull("note"),
                    upiId = it.optStringOrNull("upiId"),
                )
            },
            rates = list(o, "rateRevision") {
                RateRevisionEntity(it.getString("id"), it.getString("householdId"), it.getLong("createdAt"), it.getLong("updatedAt"),
                    it.optLongOrNull("deletedAt"), it.getString("personId"), it.getInt("effectiveFrom"), it.getLong("amountPaise"))
            },
            days = list(o, "dayEntry") {
                DayEntryEntity(it.getString("id"), it.getString("householdId"), it.getLong("createdAt"), it.getLong("updatedAt"),
                    it.optLongOrNull("deletedAt"), it.getString("personId"), it.getInt("date"), DayStatus.valueOf(it.getString("status")),
                    it.optIntOrNull("qtyMilli"), it.optLong("extraPaise", 0), it.optStringOrNull("note"))
            },
            money = list(o, "moneyEntry") {
                MoneyEntryEntity(it.getString("id"), it.getString("householdId"), it.getLong("createdAt"), it.getLong("updatedAt"),
                    it.optLongOrNull("deletedAt"), it.getString("personId"), it.getInt("date"), MoneyType.valueOf(it.getString("type")),
                    it.getLong("amountPaise"), it.optStringOrNull("mode")?.let { m -> PayMode.valueOf(m) },
                    it.optStringOrNull("recoveryMode")?.let { m -> RecoveryMode.valueOf(m) }, it.optLongOrNull("instalmentPaise"),
                    it.optStringOrNull("settlementId"), it.optStringOrNull("note"))
            },
            settlements = list(o, "settlement") {
                SettlementEntity(
                    id = it.getString("id"), householdId = it.getString("householdId"), createdAt = it.getLong("createdAt"),
                    updatedAt = it.getLong("updatedAt"), deletedAt = it.optLongOrNull("deletedAt"), personId = it.getString("personId"),
                    month = it.getInt("month"), baseEarnedPaise = it.getLong("baseEarnedPaise"),
                    leaveDeductionPaise = it.getLong("leaveDeductionPaise"), offDayPayPaise = it.getLong("offDayPayPaise"),
                    extrasPaise = it.getLong("extrasPaise"), bonusPaise = it.getLong("bonusPaise"), carryInPaise = it.getLong("carryInPaise"),
                    advanceRecoveredPaise = it.getLong("advanceRecoveredPaise"), priorPaymentsPaise = it.getLong("priorPaymentsPaise"),
                    payablePaise = it.getLong("payablePaise"), paidPaise = it.getLong("paidPaise"), carryOutPaise = it.getLong("carryOutPaise"),
                    daysWorkedHalf = it.getInt("daysWorkedHalf"), leaveUsedHalf = it.getInt("leaveUsedHalf"),
                    leaveCutHalf = it.getInt("leaveCutHalf"), closedAt = it.getLong("closedAt"),
                    mode = it.optStringOrNull("mode")?.let { m -> PayMode.valueOf(m) },
                    advancePendingPaise = it.optLong("advancePendingPaise", 0),
                )
            },
            recoveries = list(o, "advanceRecovery") {
                AdvanceRecoveryEntity(it.getString("id"), it.getString("householdId"), it.getLong("createdAt"), it.getLong("updatedAt"),
                    it.optLongOrNull("deletedAt"), it.getString("settlementId"), it.getString("advanceId"), it.getLong("amountPaise"))
            },
        )
    }

    private fun base(id: String, c: Long, u: Long, d: Long?) = JSONObject().apply {
        put("id", id); put("createdAt", c); put("updatedAt", u); putOpt("deletedAt", d)
    }

    private fun row(id: String, hid: String, c: Long, u: Long, d: Long?) = base(id, c, u, d).apply { put("householdId", hid) }

    private fun <T> list(o: JSONObject, key: String, f: (JSONObject) -> T): List<T> {
        val a = o.optJSONArray(key) ?: throw BackupFormatException("missing $key")
        return (0 until a.length()).map { f(a.getJSONObject(it)) }
    }

    private fun JSONObject.optStringOrNull(k: String): String? = if (has(k) && !isNull(k)) getString(k) else null
    private fun JSONObject.optLongOrNull(k: String): Long? = if (has(k) && !isNull(k)) getLong(k) else null
    private fun JSONObject.optIntOrNull(k: String): Int? = if (has(k) && !isNull(k)) getInt(k) else null
}
