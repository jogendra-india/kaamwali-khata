package com.kaamwalikhata.app.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.MoneyType
import com.kaamwalikhata.payroll.PayType
import com.kaamwalikhata.payroll.RecoveryMode
import java.util.UUID

/*
 * Room tables from spec section 2.7. Conventions on every row: UUID string id, createdAt and
 * updatedAt in epoch millis, nullable deletedAt for soft delete. Money is Long paise, quantity is
 * Int milli-units, dates are Int epoch days, months are Int yyyymm.
 */

fun newId(): String = UUID.randomUUID().toString()

enum class Role(val isVendor: Boolean, val emoji: String) {
    MAID(false, "🧹"),
    COOK(false, "🍳"),
    DRIVER(false, "🚗"),
    NANNY(false, "🍼"),
    CLEANER(false, "🧽"),
    GARDENER(false, "🌱"),
    WATCHMAN(false, "💂"),
    OTHER_HELPER(false, "🙂"),
    MILK(true, "🥛"),
    NEWSPAPER(true, "📰"),
    WATER(true, "💧"),
    FLOWERS(true, "🌼"),
    OTHER_VENDOR(true, "🛍️");

    /** Pay type a new person of this role starts with (S4). */
    val defaultPayType: PayType
        get() = when (this) {
            MILK, WATER, FLOWERS -> PayType.PER_UNIT
            else -> PayType.MONTHLY
        }
}

enum class QtyUnit(val stepMilli: Int) {
    LITRE(1000), HALF_LITRE_PACKET(500), CAN(1000), PIECE(1000), KG(1000)
}

enum class PayMode { CASH, UPI }

@Entity(tableName = "household")
data class HouseholdEntity(
    @PrimaryKey val id: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val name: String? = null,
    val isDefault: Boolean = true,
)

@Entity(tableName = "person", indices = [Index("householdId")])
data class PersonEntity(
    @PrimaryKey val id: String,
    val householdId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val name: String,
    val role: Role,
    val payType: PayType,
    val unit: QtyUnit? = null,
    val defaultQtyMilli: Int? = null,
    val weeklyOffMask: Int = 0,
    val paidLeaveHalfDays: Int = 0,
    val cutPayForExtraLeave: Boolean = true,
    val payForOffDayWork: Boolean = true,
    val unmarkedCountsPresent: Boolean = true,
    val startDate: Int,
    val endDate: Int? = null,
    val archived: Boolean = false,
    val phone: String? = null,
    val photoUri: String? = null,
    val sortOrder: Int = 0,
    val note: String? = null,
    val upiId: String? = null,
)

@Entity(
    tableName = "rate_revision",
    indices = [Index("householdId"), Index(value = ["personId", "effectiveFrom"], unique = true)],
)
data class RateRevisionEntity(
    @PrimaryKey val id: String,
    val householdId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val personId: String,
    val effectiveFrom: Int,
    val amountPaise: Long,
)

@Entity(
    tableName = "day_entry",
    indices = [Index("householdId"), Index(value = ["personId", "date"], unique = true)],
)
data class DayEntryEntity(
    @PrimaryKey val id: String,
    val householdId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val personId: String,
    val date: Int,
    val status: DayStatus,
    val qtyMilli: Int? = null,
    val extraPaise: Long = 0,
    val note: String? = null,
)

@Entity(tableName = "money_entry", indices = [Index("householdId"), Index("personId")])
data class MoneyEntryEntity(
    @PrimaryKey val id: String,
    val householdId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val personId: String,
    val date: Int,
    val type: MoneyType,
    val amountPaise: Long,
    val mode: PayMode? = null,
    val recoveryMode: RecoveryMode? = null,
    val instalmentPaise: Long? = null,
    val settlementId: String? = null,
    val note: String? = null,
)

@Entity(tableName = "settlement", indices = [Index("householdId"), Index("personId")])
data class SettlementEntity(
    @PrimaryKey val id: String,
    val householdId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val personId: String,
    val month: Int,
    val baseEarnedPaise: Long,
    val leaveDeductionPaise: Long,
    val offDayPayPaise: Long,
    val extrasPaise: Long,
    val bonusPaise: Long,
    val carryInPaise: Long,
    val advanceRecoveredPaise: Long,
    val priorPaymentsPaise: Long,
    val payablePaise: Long,
    val paidPaise: Long,
    val carryOutPaise: Long,
    val daysWorkedHalf: Int,
    val leaveUsedHalf: Int,
    val leaveCutHalf: Int,
    val closedAt: Long,
    val mode: PayMode? = null,
    val advancePendingPaise: Long = 0,
)

@Entity(tableName = "advance_recovery", indices = [Index("householdId"), Index("settlementId"), Index("advanceId")])
data class AdvanceRecoveryEntity(
    @PrimaryKey val id: String,
    val householdId: String,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long? = null,
    val settlementId: String,
    val advanceId: String,
    val amountPaise: Long,
)
