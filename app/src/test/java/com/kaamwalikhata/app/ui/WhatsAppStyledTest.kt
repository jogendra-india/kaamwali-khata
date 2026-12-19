package com.kaamwalikhata.app.ui

import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The slip preview shows WhatsApp's *bold* and _italic_ as styles, not as raw marks. */
class WhatsAppStyledTest {

    private fun bold(s: androidx.compose.ui.text.AnnotatedString) =
        s.spanStyles.filter { it.item.fontWeight == FontWeight.Bold }.map { s.text.substring(it.start, it.end) }

    private fun italic(s: androidx.compose.ui.text.AnnotatedString) =
        s.spanStyles.filter { it.item.fontStyle == FontStyle.Italic }.map { s.text.substring(it.start, it.end) }

    @Test
    fun slipMarksBecomeStylesAndDisappear() {
        val text = "*Sharma ji ka ghar*\n*Kamla*, December 2026\n\nDays worked: 28\n*To pay*: *₹2,800*\n\n_Made with Kaamwali Khata_"
        val s = whatsAppStyled(text)
        assertEquals(
            "Sharma ji ka ghar\nKamla, December 2026\n\nDays worked: 28\nTo pay: ₹2,800\n\nMade with Kaamwali Khata",
            s.text,
        )
        assertEquals(listOf("Sharma ji ka ghar", "Kamla", "To pay", "₹2,800"), bold(s))
        assertEquals(listOf("Made with Kaamwali Khata"), italic(s))
    }

    @Test
    fun hindiNamesAreBoldToo() {
        val s = whatsAppStyled("*कमला*, दिसंबर 2026")
        assertEquals("कमला, दिसंबर 2026", s.text)
        assertEquals(listOf("कमला"), bold(s))
    }

    @Test
    fun marksInsideWordsOrUnpairedStayAsTyped() {
        // A UPI ID with underscores, a lone star and a star pair around spaces are not formatting.
        val text = "UPI: kamla_devi_12@okaxis\n5 * 2 = 10\n* not bold *"
        val s = whatsAppStyled(text)
        assertEquals(text, s.text)
        assertTrue(s.spanStyles.isEmpty())
    }

    @Test
    fun aPairNeverSpansTwoLines() {
        val text = "*one\ntwo*"
        assertEquals(text, whatsAppStyled(text).text)
    }
}
