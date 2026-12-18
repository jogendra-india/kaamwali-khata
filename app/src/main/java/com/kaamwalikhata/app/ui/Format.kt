package com.kaamwalikhata.app.ui

import android.content.Context
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.payroll.PayType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** Money with the rupee sign and Indian grouping (₹1,25,000), Western digits in every language. */
fun rupees(paise: Long): String {
    val rupees = (abs(paise) + 50) / 100
    val sign = if (paise < 0 && rupees > 0) "−" else ""
    return "$sign₹${groupIndian(rupees)}"
}

/** Whole rupees only, for amounts that are already whole. */
fun groupIndian(n: Long): String {
    val s = n.toString()
    if (s.length <= 3) return s
    val last3 = s.takeLast(3)
    var rest = s.dropLast(3)
    val parts = ArrayList<String>()
    while (rest.length > 2) {
        parts.add(0, rest.takeLast(2))
        rest = rest.dropLast(2)
    }
    if (rest.isNotEmpty()) parts.add(0, rest)
    return parts.joinToString(",") + "," + last3
}

/** Quantity in thousandths as "2", "2.5" or "0.25". */
fun qty(milli: Long): String {
    val whole = milli / 1000
    val frac = milli % 1000
    if (frac == 0L) return whole.toString()
    val f = frac.toString().padStart(3, '0').trimEnd('0')
    return "$whole.$f"
}

/** Half-day counts as "2", "2.5". */
fun halves(h: Int): String = if (h % 2 == 0) (h / 2).toString() else "${h / 2}.5"

fun Context.weekdayShort(d: DayOfWeek): String = resources.getStringArray(R.array.weekdays_short)[d.value - 1]
fun Context.weekdayLong(d: DayOfWeek): String = resources.getStringArray(R.array.weekdays_long)[d.value - 1]
fun Context.monthShort(m: Int): String = resources.getStringArray(R.array.months_short)[m - 1]
fun Context.monthLong(m: Int): String = resources.getStringArray(R.array.months_long)[m - 1]

/** "18 Dec" / "18 दिसंबर". */
fun Context.shortDate(d: LocalDate): String = "${d.dayOfMonth} ${monthShort(d.monthValue)}"

/** "18 Dec 2026". */
fun Context.longDate(d: LocalDate): String = "${d.dayOfMonth} ${monthShort(d.monthValue)} ${d.year}"

/** "December 2026". */
fun Context.monthYear(m: YearMonth): String = "${monthLong(m.monthValue)} ${m.year}"

/** "Fri, 18 Dec". */
fun Context.dayHeader(d: LocalDate): String = "${weekdayShort(d.dayOfWeek)}, ${shortDate(d)}"

fun Context.daysText(halfDays: Int): String {
    val count = if (halfDays == 2) 1 else 2
    return resources.getQuantityString(R.plurals.days, count, halves(halfDays))
}

fun Context.timeText(minutes: Int): String {
    val h = minutes / 60
    val m = minutes % 60
    val h12 = if (h % 12 == 0) 12 else h % 12
    return "%d:%02d %s".format(h12, m, if (h < 12) "AM" else "PM")
}

fun Role.labelRes(): Int = when (this) {
    Role.MAID -> R.string.role_maid
    Role.COOK -> R.string.role_cook
    Role.DRIVER -> R.string.role_driver
    Role.NANNY -> R.string.role_nanny
    Role.CLEANER -> R.string.role_cleaner
    Role.GARDENER -> R.string.role_gardener
    Role.WATCHMAN -> R.string.role_watchman
    Role.OTHER_HELPER -> R.string.role_other_helper
    Role.MILK -> R.string.role_milk
    Role.NEWSPAPER -> R.string.role_newspaper
    Role.WATER -> R.string.role_water
    Role.FLOWERS -> R.string.role_flowers
    Role.OTHER_VENDOR -> R.string.role_other_vendor
}

fun QtyUnit.labelRes(): Int = when (this) {
    QtyUnit.LITRE -> R.string.unit_litre
    QtyUnit.HALF_LITRE_PACKET -> R.string.unit_half_litre_packet
    QtyUnit.CAN -> R.string.unit_can
    QtyUnit.PIECE -> R.string.unit_piece
    QtyUnit.KG -> R.string.unit_kg
}

fun PayType.labelRes(): Int = when (this) {
    PayType.MONTHLY -> R.string.pay_monthly
    PayType.DAILY -> R.string.pay_daily
    PayType.PER_UNIT -> R.string.pay_per_unit
}

/** Weekday names in a bit mask (bit 0 = Monday), joined with commas. */
fun Context.offDays(mask: Int): String =
    DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.joinToString(", ") { weekdayLong(it) }

/** Parses whole rupees typed by the user into paise; null when blank or not a number. */
fun parseRupees(text: String): Long? {
    val digits = text.filter { it.isDigit() }
    if (digits.isEmpty() || digits.length > 9) return null
    return digits.toLong() * 100
}

/** Plural count for a quantity in thousandths: exactly one unit is singular, anything else plural. */
fun pluralCount(milli: Long): Int = if (milli == 1000L) 1 else 5

/**
 * A quantity with its unit word in the right form: "1 litre", "19 litres", "3 cans".
 * Half-litre packets are counted in litres (AC-9 steps them by 0.5), so they read
 * "1.5 litres · 3 packets" and never "1.5 ½ litre packet".
 */
fun Context.qtyWithUnit(milli: Long, unit: QtyUnit): String {
    val res = resources
    return when (unit) {
        QtyUnit.LITRE -> res.getQuantityString(R.plurals.unit_n_litre, pluralCount(milli), qty(milli))
        QtyUnit.HALF_LITRE_PACKET -> {
            val litres = res.getQuantityString(R.plurals.unit_n_litre, pluralCount(milli), qty(milli))
            val packets = milli / 500
            if (milli % 500 != 0L || packets == 0L) litres
            else getString(R.string.qty_and_packets, litres, res.getQuantityString(R.plurals.unit_n_packet, packets.toInt().coerceAtMost(1_000_000), packets.toString()))
        }
        QtyUnit.CAN -> res.getQuantityString(R.plurals.unit_n_can, pluralCount(milli), qty(milli))
        QtyUnit.PIECE -> res.getQuantityString(R.plurals.unit_n_piece, pluralCount(milli), qty(milli))
        QtyUnit.KG -> res.getQuantityString(R.plurals.unit_n_kg, pluralCount(milli), qty(milli))
    }
}

/** The unit word shown beside a quantity stepper, matching the number: "1 litre", "2 litres". */
fun QtyUnit.wordRes(): Int = when (this) {
    QtyUnit.LITRE, QtyUnit.HALF_LITRE_PACKET -> R.plurals.unit_w_litre
    QtyUnit.CAN -> R.plurals.unit_w_can
    QtyUnit.PIECE -> R.plurals.unit_w_piece
    QtyUnit.KG -> R.plurals.unit_w_kg
}

fun Context.unitWord(milli: Long, unit: QtyUnit): String = resources.getQuantityString(unit.wordRes(), pluralCount(milli))
