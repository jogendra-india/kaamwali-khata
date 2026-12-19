package com.kaamwalikhata.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.navigation.compose.rememberNavController
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.kaamwalikhata.app.data.PayMode
import com.kaamwalikhata.app.data.PersonForm
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.app.data.toInt
import com.kaamwalikhata.app.ui.theme.KhataTheme
import com.kaamwalikhata.app.ui.BackupScreen
import com.kaamwalikhata.app.ui.LanguageScreen
import com.kaamwalikhata.app.ui.MonthScreen
import com.kaamwalikhata.app.ui.PastScreen
import com.kaamwalikhata.app.ui.PersonFormScreen
import com.kaamwalikhata.app.ui.SettingsScreen
import com.kaamwalikhata.app.ui.Nav
import com.kaamwalikhata.app.ui.PayScreen
import com.kaamwalikhata.app.ui.PersonScreen
import com.kaamwalikhata.app.ui.ProvideUndo
import com.kaamwalikhata.app.ui.SlipPdf
import com.kaamwalikhata.app.ui.daysText
import com.kaamwalikhata.app.ui.monthYear
import com.kaamwalikhata.app.ui.qtyWithUnit
import com.kaamwalikhata.app.ui.SlipScreen
import com.kaamwalikhata.app.ui.slipModel
import com.kaamwalikhata.app.notify.Reminders
import com.kaamwalikhata.app.ui.TodayScreen
import com.kaamwalikhata.payroll.DayStatus
import com.kaamwalikhata.payroll.MoneyType
import com.kaamwalikhata.payroll.PayType
import com.kaamwalikhata.payroll.RecoveryMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.YearMonth

/**
 * AC-28: S3, S5, S8, S9 and S10 in both languages and both themes, with no clipped text.
 * Each image is 1080 x 2160, which is also a valid Play Store phone screenshot.
 *
 * The "small" set repeats every screen (plus Settings, the add/edit form, Backup, Past and the
 * language picker) on a 320 dp phone with text at 1.3x (AC-26), and also fails on a word broken
 * across lines (a label wrapping one letter per line) and on a button with no name for TalkBack.
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private enum class Screen { TODAY, PERSON, PAY, SLIP, MONTH, MILK, SETTINGS, FORM_NEW, FORM_MILK, BACKUP, PAST, LANGUAGE }

    @Test @Config(sdk = [34], qualifiers = "en-w360dp-h720dp-xxhdpi")
    fun englishLight() = shoot("en", "light")

    @Test @Config(sdk = [34], qualifiers = "en-w360dp-h720dp-night-xxhdpi")
    fun englishDark() = shoot("en", "dark")

    @Test @Config(sdk = [34], qualifiers = "hi-w360dp-h720dp-xxhdpi")
    fun hindiLight() = shoot("hi", "light")

    @Test @Config(sdk = [34], qualifiers = "hi-w360dp-h720dp-night-xxhdpi")
    fun hindiDark() = shoot("hi", "dark")

    @Test @Config(sdk = [34], qualifiers = "en-w320dp-h640dp-xhdpi")
    fun smallEnglishLight() = shoot("en", "light", small = true)

    @Test @Config(sdk = [34], qualifiers = "en-w320dp-h640dp-night-xhdpi")
    fun smallEnglishDark() = shoot("en", "dark", small = true)

    @Test @Config(sdk = [34], qualifiers = "hi-w320dp-h640dp-xhdpi")
    fun smallHindiLight() = shoot("hi", "light", small = true)

    @Test @Config(sdk = [34], qualifiers = "hi-w320dp-h640dp-night-xhdpi")
    fun smallHindiDark() = shoot("hi", "dark", small = true)

    private fun shoot(lang: String, theme: String, small: Boolean = false) {
        val app = ApplicationProvider.getApplicationContext<KhataApp>()
        val today = LocalDate.now()
        val cur = YearMonth.from(today)
        val prev = cur.minusMonths(1)
        val ids = runBlocking { seed(app, lang, today, small) }
        val sunita = ids.first()
        val milk = ids.last()

        var screen by mutableStateOf(Screen.TODAY)
        compose.setContent {
            val base = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(base.density, if (small) 1.3f else base.fontScale)) {
            KhataTheme {
                val snack = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()
                val controller = rememberNavController()
                val nav = remember(controller) { Nav(controller) }
                ProvideUndo(snack, scope) {
                    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(Modifier.fillMaxSize()) {
                            when (screen) {
                                Screen.TODAY -> TodayScreen(nav)
                                Screen.PERSON -> PersonScreen(nav, sunita, cur)
                                Screen.PAY -> PayScreen(nav, sunita, cur)
                                Screen.SLIP -> SlipScreen(nav, sunita, prev)
                                Screen.MONTH -> MonthScreen(nav)
                                Screen.MILK -> PersonScreen(nav, milk, cur)
                                Screen.SETTINGS -> SettingsScreen(nav, {}, {})
                                Screen.FORM_NEW -> PersonFormScreen(nav, null)
                                Screen.FORM_MILK -> PersonFormScreen(nav, milk)
                                Screen.BACKUP -> BackupScreen(nav)
                                Screen.PAST -> PastScreen(nav)
                                Screen.LANGUAGE -> LanguageScreen {}
                            }
                        }
                    }
                }
            }
            }
        }

        val clipped = mutableListOf<String>()
        val unnamed = mutableListOf<String>()
        val smallTargets = mutableListOf<String>()
        val zeroMinus = mutableListOf<String>()
        val prefix = if (small) "small_" else ""
        val dir = File(System.getProperty("screenshots.dir") ?: "build/outputs/screenshots").apply { mkdirs() }
        Screen.entries.forEachIndexed { i, s ->
            screen = s
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            val bmp = drawWindow()
            File(dir, "$prefix${lang}_${theme}_${i + 1}_${s.name.lowercase()}.png").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            clipped += clippedTexts(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).map { "${s.name}: $it" }
            unnamed += unnamedButtons(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).map { "${s.name}: $it" }
            zeroMinus += textsMatching(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode(), Regex("−₹0(?![0-9,])")).map { "${s.name}: $it" }
            if (small) smallTargets += reportSmallTargets(File(dir, "a11y_targets_${lang}_$theme.txt"), s.name, compose.onRoot().fetchSemanticsNode())
        }
        // The PDF slip's page for last month, drawn at 2x into a PNG (PdfDocument itself needs a real phone).
        if (!small) runBlocking {
            val b = app.container.repo.current().byId(sunita)!!
            val slip = slipModel(Reminders.withLanguage(app, lang), b, prev, app.container.repo.current().household?.name)
            val page = Bitmap.createBitmap(SlipPdf.PAGE_WIDTH * 2, SlipPdf.PAGE_HEIGHT * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(page).apply { scale(2f, 2f) }
            SlipPdf.render(app, slip, canvas)
            File(dir, "pdf_slip_$lang.png").outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val l = Reminders.withLanguage(app, lang)
            val card = com.kaamwalikhata.app.ui.RecapCard.render(
                app,
                com.kaamwalikhata.app.ui.RecapCard.Content(
                    title = l.getString(R.string.recap_title) + " · " + l.monthYear(prev),
                    headline = com.kaamwalikhata.app.ui.rupees(6500_00L),
                    sub = l.getString(R.string.recap_people, l.resources.getQuantityString(R.plurals.people, 3, 3)),
                    lines = listOf(l.getString(R.string.recap_came, "Sunita", l.daysText(50)), l.getString(R.string.recap_milk, l.qtyWithUnit(30_000, com.kaamwalikhata.app.data.QtyUnit.LITRE))),
                    footer = l.getString(R.string.slip_footer),
                ),
            )
            File(dir, "recap_card_$lang.png").outputStream().use { card.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue("Clipped text in $prefix$lang/$theme:\n" + clipped.joinToString("\n"), clipped.isEmpty())
        assertTrue("Buttons with no name for TalkBack in $prefix$lang/$theme:\n" + unnamed.joinToString("\n"), unnamed.isEmpty())
        assertTrue("A minus sign on a zero amount in $prefix$lang/$theme:\n" + zeroMinus.joinToString("\n"), zeroMinus.isEmpty())
        assertTrue("Touch targets under 56 dp in $prefix$lang/$theme (AC-23):\n" + smallTargets.joinToString("\n"), smallTargets.isEmpty())
    }

    /** A line that ends inside a word: the next line starts with the rest of the same word. */
    private fun brokenWord(r: TextLayoutResult): Boolean {
        val t = r.layoutInput.text.text
        fun wordChar(c: Char) = c.isLetterOrDigit() ||
            Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() }
        return (1 until r.lineCount).any { i ->
            val end = r.getLineEnd(i - 1)
            val start = r.getLineStart(i)
            end in 1..t.length && start in t.indices && wordChar(t[end - 1]) && wordChar(t[start])
        }
    }

    private fun textsMatching(root: SemanticsNode, re: Regex): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.Text)?.forEach { if (re.containsMatchIn(it.text)) out += it.text }
            n.children.forEach(::walk)
        }
        walk(root)
        return out
    }

    /** Anything you can tap with no text or content description on it or inside it, which TalkBack reads (AC-26). */
    private fun unnamedButtons(root: SemanticsNode): List<String> {
        val out = mutableListOf<String>()
        fun named(n: SemanticsNode): Boolean =
            n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.isNotBlank() } == true ||
                n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.isNotBlank() } == true ||
                n.config.getOrNull(SemanticsProperties.EditableText) != null ||
                n.children.any(::named)
        fun walk(n: SemanticsNode) {
            if (n.config.contains(SemanticsActions.OnClick) && !named(n)) out += "tap target at ${n.boundsInRoot} has no name"
            n.children.forEach(::walk)
        }
        walk(root)
        return out
    }

    /** Lists tap targets under 48 dp and under 56 dp (AC-23) in a text file next to the screenshots; reported, not failed. */
    private fun reportSmallTargets(out: File, screen: String, root: SemanticsNode): List<String> {
        val density = compose.activity.resources.displayMetrics.density
        val small = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            if (n.config.contains(SemanticsActions.OnClick) && n.config.getOrNull(SemanticsProperties.Disabled) == null) {
                // The touch area is the whole layout node, which Material widens to the minimum touch size.
                val w = maxOf(n.size.width, n.layoutInfo.width) / density
                val h = maxOf(n.size.height, n.layoutInfo.height) / density
                val name = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                    ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty()
                if (minOf(w, h) < 56f) {
                    val line = "$screen ${"%.0f".format(w)}x${"%.0f".format(h)}dp ${if (minOf(w, h) < 48f) "UNDER48" else "UNDER56"} ${name.take(30)}"
                    out.appendText(line + "\n")
                    // Calendar days are the one known exception: seven across a 320 dp phone leaves about 40 dp each.
                    val calendarDay = (screen == "PERSON" || screen == "MILK") && name.firstOrNull()?.isDigit() == true
                    if (!calendarDay) small += line
                }
            }
            n.children.forEach(::walk)
        }
        walk(root)
        return small
    }

    /** Draws the activity's window into a bitmap (PixelCopy isn't available under Robolectric). */
    private fun drawWindow(): Bitmap {
        var bmp: Bitmap? = null
        compose.runOnUiThread {
            val v = compose.activity.window.decorView
            bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        }
        return bmp!!
    }

    /** Text that ran wider than its box or was cut short with an ellipsis. */
    private fun clippedTexts(root: SemanticsNode): List<String> {
        val out = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.let { get ->
                val results = mutableListOf<TextLayoutResult>()
                if (get(results) == true) {
                    val r = results.firstOrNull()
                    // Compare the drawn lines with the box. (didOverflowWidth compares the paragraph's
                    // max width, which is always true for wrap-content text, so it isn't used.)
                    val cut = r != null && r.lineCount > 0 && (r.size.width == 0 ||
                        (0 until r.lineCount).any { r.isLineEllipsized(it) || r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 1f } ||
                            r.getLineBottom(r.lineCount - 1) > r.size.height + 1f
                        )
                    val broken = r != null && brokenWord(r)
                    if (broken) {
                        val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                        out += "word split across lines: " + text.orEmpty() + " (box ${r!!.size}, lines ${r.lineCount})"
                    }
                    if (cut) {
                        val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
                            ?: n.config.getOrNull(SemanticsProperties.EditableText)?.text
                        out += text.orEmpty() + " (box ${r.size}, lines ${r.lineCount})"
                    }
                }
            }
            n.children.forEach(::walk)
        }
        walk(root)
        return out
    }

    private suspend fun seed(app: KhataApp, lang: String, today: LocalDate, small: Boolean): List<String> {
        val c = app.container
        c.settingsStore.setLanguage(lang)
        c.settingsStore.setCoachDone()
        c.settingsStore.setNotifAsked()
        c.settingsStore.setRecapSeen(YearMonth.from(today).toInt())
        val hi = lang == "hi"
        val cur = YearMonth.from(today)
        val prev = cur.minusMonths(1)
        val start = prev.atDay(1)
        fun form(name: String, role: Role, pay: PayType, paise: Long, phone: String? = null, unit: QtyUnit? = null) = PersonForm(
            name = name, role = role, payType = pay, amountPaise = paise,
            unit = unit, defaultQtyMilli = unit?.let { 1000 }, weeklyOffMask = 0, startDate = start,
            phone = phone, photoUri = null, paidLeaveHalfDays = 4,
            cutPayForExtraLeave = true, payForOffDayWork = true, unmarkedCountsPresent = true,
        )
        val repo = c.repo
        repo.setHouseholdName(if (hi) "शर्मा परिवार" else "Sharma family")
        val sunita = repo.addPerson(form(if (hi) "सुनीता" else "Sunita", Role.MAID, PayType.MONTHLY, 6000_00, "9876543210"))
        val ramesh = repo.addPerson(form(if (hi) "रमेश" else "Ramesh", Role.DRIVER, PayType.MONTHLY, 15000_00))
        val lakshmi = repo.addPerson(form(if (hi) "लक्ष्मी" else "Lakshmi", Role.COOK, PayType.MONTHLY, 4500_00))
        val milk = repo.addPerson(form(if (hi) "दूधवाले भैया" else "Milkman", Role.MILK, PayType.PER_UNIT, 64_00, unit = if (small) QtyUnit.HALF_LITRE_PACKET else QtyUnit.LITRE))

        // Last month: a few days off, an advance, then everyone paid.
        repo.setDay(sunita, prev.atDay(6), DayStatus.ABSENT)
        repo.setDay(sunita, prev.atDay(13), DayStatus.HALF_DAY)
        repo.setDay(sunita, prev.atDay(20), DayStatus.ABSENT)
        repo.setDay(sunita, prev.atDay(21), DayStatus.ABSENT)
        repo.addMoney(sunita, MoneyType.ADVANCE, 1000_00, prev.atDay(9), null, RecoveryMode.FULL)
        repo.setDay(milk, prev.atDay(12), DayStatus.PRESENT, qtyMilli = 2000)
        repo.setDay(milk, prev.atDay(25), DayStatus.ABSENT, qtyMilli = 0)
        for (id in listOf(sunita, ramesh, lakshmi, milk)) {
            val payable = repo.current().byId(id)!!.computeForSettlement(prev).payablePaise
            // Small set: Lakshmi was handed ₹6,000 extra, so this month's Month tab shows "Owes you" for her.
            val extra = if (small && id == lakshmi) 6000_00L else 0L
            repo.closeMonth(id, prev, payable + extra, if (id == ramesh) PayMode.CASH else PayMode.UPI, today)
        }

        // This month so far.
        fun day(d: Int) = cur.atDay(d.coerceAtMost(today.dayOfMonth))
        if (today.dayOfMonth > 3) repo.setDay(sunita, day(3), DayStatus.ABSENT)
        if (today.dayOfMonth > 8) repo.setDay(sunita, day(8), DayStatus.HALF_DAY)
        if (today.dayOfMonth > 5) repo.setDay(lakshmi, day(5), DayStatus.ABSENT)
        if (today.dayOfMonth > 2) repo.setDay(milk, day(2), DayStatus.PRESENT, qtyMilli = 2000)
        repo.addMoney(ramesh, MoneyType.ADVANCE, 2000_00, day(1), null, RecoveryMode.FULL)
        repo.addMoney(sunita, MoneyType.BONUS, 500_00, day(1), null)
        // A raise from this month, so the person screen shows the pay changes card.
        repo.editPerson(sunita, form(if (hi) "सुनीता" else "Sunita", Role.MAID, PayType.MONTHLY, 6500_00, "9876543210"), cur.atDay(1))
        return listOf(sunita, ramesh, lakshmi, milk)
    }
}
