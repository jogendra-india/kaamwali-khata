package com.kaamwalikhata.app.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertTrue
import org.junit.Test

/** AC-23: text at least 4.5:1 in both themes, body text at least 16 sp. */
class ContrastTest {
    private val themes = listOf("light" to (LightScheme to LightKhata), "dark" to (DarkScheme to DarkKhata))

    private fun check(fails: MutableList<String>, what: String, fg: Color, bg: Color) {
        val r = contrast(fg, bg)
        if (r < 4.5f) fails += "$what: ${"%.2f".format(r)}"
    }

    @Test
    fun textReadsOnEverySurface() {
        val fails = mutableListOf<String>()
        themes.forEach { (name, pair) ->
            val (s: ColorScheme, k: KhataColors) = pair
            val surfaces = listOf("background" to s.background, "surface" to s.surface, "surfaceVariant" to s.surfaceVariant, "surfaceContainerHigh" to s.surfaceContainerHigh)
            surfaces.forEach { (sn, bg) ->
                check(fails, "$name onSurface on $sn", s.onSurface, bg)
                check(fails, "$name onSurfaceVariant on $sn", s.onSurfaceVariant, bg)
                check(fails, "$name primary on $sn", s.primary, bg)
                check(fails, "$name presentInk on $sn", k.presentInk, bg)
                check(fails, "$name absentInk on $sn", k.absentInk, bg)
                check(fails, "$name warnInk on $sn", k.warnInk, bg)
            }
            check(fails, "$name onPrimary", s.onPrimary, s.primary)
            check(fails, "$name onPrimaryContainer", s.onPrimaryContainer, s.primaryContainer)
            check(fails, "$name onSecondary", s.onSecondary, s.secondary)
            check(fails, "$name onSecondaryContainer", s.onSecondaryContainer, s.secondaryContainer)
            listOf(
                "present" to k.present, "absent" to k.absent, "halfDay" to k.halfDay, "paidHoliday" to k.paidHoliday,
                "weeklyOff" to k.weeklyOff, "offWorked" to k.offWorked, "marigold" to k.marigold, "teal" to k.teal,
            ).forEach { (cn, c) -> check(fails, "$name text on filled $cn", inkOn(c), c) }
        }
        assertTrue("Contrast under 4.5:1:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    @Test
    fun bodyTextIsAtLeast16sp() {
        listOf(KhataType.bodyLarge, KhataType.bodyMedium, KhataType.bodySmall).forEach {
            assertTrue("Body text ${it.fontSize}", it.fontSize.value >= 16f)
        }
    }
}
