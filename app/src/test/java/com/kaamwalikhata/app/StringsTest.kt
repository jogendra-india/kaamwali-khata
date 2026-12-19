package com.kaamwalikhata.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Checks on the string files themselves (AC-1, AC-31 and the text bugs found in KirayaBook):
 * every English string has a Hindi one with the same placeholders, and no text carries
 * an escaped "&amp;", an empty "()", a word typed twice, or anything about a lost streak.
 */
class StringsTest {
    private data class Res(val name: String, val texts: List<String>, val translatable: Boolean)

    private fun load(path: String): Map<String, Res> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(File(path))
        val out = LinkedHashMap<String, Res>()
        val nodes = doc.documentElement.childNodes
        for (i in 0 until nodes.length) {
            val e = nodes.item(i) as? Element ?: continue
            val name = e.getAttribute("name")
            val translatable = e.getAttribute("translatable") != "false"
            val texts = when (e.tagName) {
                "string" -> listOf(e.textContent)
                "plurals", "string-array" -> (0 until e.childNodes.length).mapNotNull { (e.childNodes.item(it) as? Element)?.textContent }
                else -> continue
            }
            out[name] = Res(name, texts, translatable)
        }
        return out
    }

    private val en = load("src/main/res/values/strings.xml")
    private val hi = load("src/main/res/values-hi/strings.xml")

    private fun args(s: String) = Regex("%(\\d+)\\$[sd]").findAll(s).map { it.value }.toSortedSet()

    @Test
    fun everyStringHasHindiWithTheSamePlaceholders() {
        val missing = en.values.filter { it.translatable && it.name !in hi }.map { it.name }
        assertTrue("No Hindi for: $missing", missing.isEmpty())
        val extra = hi.keys - en.keys
        assertTrue("Hindi only: $extra", extra.isEmpty())
        en.values.filter { it.name in hi }.forEach { r ->
            val a = r.texts.flatMap { args(it) }.toSortedSet()
            val b = hi.getValue(r.name).texts.flatMap { args(it) }.toSortedSet()
            assertEquals("Placeholders differ in ${r.name}", a, b)
        }
    }

    @Test
    fun hindiTextHasNoEnglishWords() {
        // Brands and the one sample line in English on the language picker are allowed (AC-1).
        val allowed = setOf("WhatsApp", "UPI", "ID", "GPay", "PhonePe", "Paytm", "PDF", "Android", "Google", "MITAO")
        val bad = hi.values.filter { it.name != "lang_en_sample" }.flatMap { r ->
            r.texts.flatMap { t ->
                Regex("[A-Za-z]{2,}").findAll(t.replace(Regex("%\\d+\\$[sd]"), "")).map { it.value }
                    .filter { it !in allowed }.map { "${r.name}: $it" }.toList()
            }
        }
        assertTrue("English words in Hindi strings: $bad", bad.isEmpty())
    }

    @Test
    fun noEscapedOrEmptyOrDoubledText() {
        val problems = mutableListOf<String>()
        for ((lang, map) in listOf("en" to en, "hi" to hi)) {
            for (r in map.values) for (t in r.texts) {
                if ("&amp;" in t || "&lt;" in t || "&gt;" in t || "&quot;" in t) problems += "$lang ${r.name}: escaped HTML in \"$t\""
                if (Regex("\\(\\s*\\)").containsMatchIn(t)) problems += "$lang ${r.name}: empty brackets in \"$t\""
                val words = t.split(Regex("[\\s,.;:!?।]+")).filter { it.isNotBlank() }
                words.zipWithNext().firstOrNull { (a, b) -> a.equals(b, ignoreCase = true) && a.any(Char::isLetter) }
                    ?.let { problems += "$lang ${r.name}: \"${it.first}\" twice in \"$t\"" }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    @Test
    fun nothingTalksAboutALostStreak() {
        val words = listOf("lost", "broke", "missed", "टूटा", "टूट गया", "खो दिया", "खो गया")
        val bad = (en.values + hi.values).flatMap { r -> r.texts.filter { t -> words.any { t.contains(it, ignoreCase = true) } }.map { "${r.name}: $it" } }
        assertTrue("AC-31: $bad", bad.isEmpty())
    }
}
