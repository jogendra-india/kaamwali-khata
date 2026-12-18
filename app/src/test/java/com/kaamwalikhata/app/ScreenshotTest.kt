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
import androidx.compose.ui.Modifier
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
import com.kaamwalikhata.app.ui.MonthScreen
import com.kaamwalikhata.app.ui.Nav
import com.kaamwalikhata.app.ui.PayScreen
import com.kaamwalikhata.app.ui.PersonScreen
import com.kaamwalikhata.app.ui.ProvideUndo
import com.kaamwalikhata.app.ui.SlipPdf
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
 */
@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreenshotTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private enum class Screen { TODAY, PERSON, PAY, SLIP, MONTH }

    @Test @Config(sdk = [34], qualifiers = "en-w360dp-h720dp-xxhdpi")
    fun englishLight() = shoot("en", "light")

    @Test @Config(sdk = [34], qualifiers = "en-w360dp-h720dp-night-xxhdpi")
    fun englishDark() = shoot("en", "dark")

    @Test @Config(sdk = [34], qualifiers = "hi-w360dp-h720dp-xxhdpi")
    fun hindiLight() = shoot("hi", "light")

    @Test @Config(sdk = [34], qualifiers = "hi-w360dp-h720dp-night-xxhdpi")
    fun hindiDark() = shoot("hi", "dark")

    private fun shoot(lang: String, theme: String) {
        val app = ApplicationProvider.getApplicationContext<KhataApp>()
        val today = LocalDate.now()
        val cur = YearMonth.from(today)
        val prev = cur.minusMonths(1)
        val ids = runBlocking { seed(app, lang, today) }
        val sunita = ids.first()

        var screen by mutableStateOf(Screen.TODAY)
        compose.setContent {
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
                            }
                        }
                    }
                }
            }
        }

        val clipped = mutableListOf<String>()
        val dir = File(System.getProperty("screenshots.dir") ?: "build/outputs/screenshots").apply { mkdirs() }
        Screen.entries.forEachIndexed { i, s ->
            screen = s
            compose.mainClock.advanceTimeBy(2_000)
            compose.waitForIdle()
            val bmp = drawWindow()
            File(dir, "${lang}_${theme}_${i + 1}_${s.name.lowercase()}.png").outputStream().use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            clipped += clippedTexts(compose.onRoot(useUnmergedTree = true).fetchSemanticsNode()).map { "${s.name}: $it" }
        }
        // The PDF slip's page for last month, drawn at 2x into a PNG (PdfDocument itself needs a real phone).
        runBlocking {
            val b = app.container.repo.current().byId(sunita)!!
            val slip = slipModel(Reminders.withLanguage(app, lang), b, prev, app.container.repo.current().household?.name)
            val page = Bitmap.createBitmap(SlipPdf.PAGE_WIDTH * 2, SlipPdf.PAGE_HEIGHT * 2, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(page).apply { scale(2f, 2f) }
            SlipPdf.render(app, slip, canvas)
            File(dir, "pdf_slip_$lang.png").outputStream().use { page.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue("Clipped text in $lang/$theme:\n" + clipped.joinToString("\n"), clipped.isEmpty())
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

    private suspend fun seed(app: KhataApp, lang: String, today: LocalDate): List<String> {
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
        val milk = repo.addPerson(form(if (hi) "दूधवाले भैया" else "Milkman", Role.MILK, PayType.PER_UNIT, 64_00, unit = QtyUnit.LITRE))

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
            repo.closeMonth(id, prev, payable, if (id == ramesh) PayMode.CASH else PayMode.UPI, today)
        }

        // This month so far.
        fun day(d: Int) = cur.atDay(d.coerceAtMost(today.dayOfMonth))
        if (today.dayOfMonth > 3) repo.setDay(sunita, day(3), DayStatus.ABSENT)
        if (today.dayOfMonth > 8) repo.setDay(sunita, day(8), DayStatus.HALF_DAY)
        if (today.dayOfMonth > 5) repo.setDay(lakshmi, day(5), DayStatus.ABSENT)
        if (today.dayOfMonth > 2) repo.setDay(milk, day(2), DayStatus.PRESENT, qtyMilli = 2000)
        repo.addMoney(ramesh, MoneyType.ADVANCE, 2000_00, day(1), null, RecoveryMode.FULL)
        repo.addMoney(sunita, MoneyType.BONUS, 500_00, day(1), null)
        return listOf(sunita, ramesh, lakshmi, milk)
    }
}
