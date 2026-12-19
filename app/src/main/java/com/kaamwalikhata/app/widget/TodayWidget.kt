package com.kaamwalikhata.app.widget

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.kaamwalikhata.app.MainActivity
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.container
import com.kaamwalikhata.app.data.QtyUnit
import com.kaamwalikhata.app.data.Snapshot
import com.kaamwalikhata.app.notify.Reminders
import com.kaamwalikhata.app.ui.dayHeader
import com.kaamwalikhata.app.ui.qtyWithUnit
import com.kaamwalikhata.payroll.Resolved
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import java.time.LocalDate

/** One line of the widget: a name and what today looks like for them. */
data class WidgetRow(val name: String, val status: String, val auto: Boolean)

data class WidgetModel(val title: String, val rows: List<WidgetRow>, val more: Int, val anyAuto: Boolean, val doneText: String?)

/** What the Today widget shows (US-21), built from the same snapshot as the Today tab. */
fun widgetModel(ctx: Context, snap: Snapshot, date: LocalDate, max: Int = 5): WidgetModel {
    val due = snap.onDate(date)
    val rows = due.map { b ->
        val info = b.resolve(date)
        val status = when {
            b.isVendor && info.resolved != Resolved.OFF && info.resolved != Resolved.ABSENT ->
                ctx.qtyWithUnit(info.qtyMilli.toLong(), b.person.unit ?: QtyUnit.LITRE)
            else -> when (info.resolved) {
                Resolved.PRESENT, Resolved.PRESENT_AUTO -> ctx.getString(R.string.present)
                Resolved.ABSENT -> ctx.getString(R.string.absent)
                Resolved.HALF_DAY -> ctx.getString(R.string.half_day)
                Resolved.PAID_HOLIDAY -> ctx.getString(R.string.paid_holiday)
                Resolved.OFF -> ctx.getString(R.string.off_day)
                Resolved.OFF_WORKED -> ctx.getString(R.string.worked_off_day)
                else -> ctx.getString(R.string.widget_unmarked)
            }
        }
        WidgetRow(b.person.name, status, auto = b.isScheduled(date) && b.dayEntry(date) == null)
    }
    val anyAuto = rows.any { it.auto }
    return WidgetModel(
        title = ctx.getString(R.string.widget_title, ctx.dayHeader(date)),
        rows = rows.take(max),
        more = (rows.size - max).coerceAtLeast(0),
        anyAuto = anyAuto,
        doneText = if (!anyAuto && rows.isNotEmpty()) ctx.getString(R.string.n_done) else null,
    )
}

class TodayWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val app = context.applicationContext
        val snap = app.container.snapshot.filterNotNull().first()
        val ctx = Reminders.localized(app)
        val model = widgetModel(ctx, snap, LocalDate.now())
        val empty = ctx.getString(R.string.widget_empty)
        val button = ctx.getString(R.string.all_came_button)
        val moreText = if (model.more > 0) ctx.resources.getQuantityString(R.plurals.and_more, model.more, model.more) else null
        provideContent { Content(model, empty, button, moreText) }
    }

    @androidx.compose.runtime.Composable
    private fun Content(m: WidgetModel, empty: String, button: String, moreText: String?) {
        val bg = ColorProvider(day = Color(0xFFFFF8EE), night = Color(0xFF14181B))
        val ink = ColorProvider(day = Color(0xFF1F2328), night = Color(0xFFECEFF1))
        val soft = ColorProvider(day = Color(0xFF4A5056), night = Color(0xFFBFC6CC))
        val teal = ColorProvider(day = Color(0xFF0C7473), night = Color(0xFF4FB3B1))
        val onTeal = ColorProvider(day = Color.White, night = Color(0xFF00302F))
        Column(
            GlanceModifier.fillMaxSize().background(bg).cornerRadius(20.dp).padding(14.dp)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            Text(m.title, style = TextStyle(color = ink, fontSize = 17.sp, fontWeight = FontWeight.Bold), maxLines = 1)
            Spacer(GlanceModifier.height(6.dp))
            if (m.rows.isEmpty()) {
                Text(empty, style = TextStyle(color = soft, fontSize = 16.sp))
            }
            m.rows.forEach { r ->
                Row(GlanceModifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, style = TextStyle(color = ink, fontSize = 16.sp), maxLines = 1, modifier = GlanceModifier.defaultWeight())
                    Text(r.status, style = TextStyle(color = soft, fontSize = 16.sp), maxLines = 1)
                }
            }
            moreText?.let { Text(it, style = TextStyle(color = soft, fontSize = 14.sp)) }
            Spacer(GlanceModifier.defaultWeight())
            if (m.anyAuto) {
                Box(
                    GlanceModifier.fillMaxWidth().height(56.dp).background(teal).cornerRadius(28.dp)
                        .clickable(actionRunCallback<AllCameAction>()),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(button, style = TextStyle(color = onTeal, fontSize = 16.sp, fontWeight = FontWeight.Bold), maxLines = 1)
                }
            } else if (m.doneText != null) {
                Text(m.doneText, style = TextStyle(color = teal, fontSize = 16.sp, fontWeight = FontWeight.Medium), maxLines = 2)
            }
        }
    }

    companion object {
        /** Redraws every Today widget; called after any change to the data. */
        suspend fun refresh(context: Context) {
            val ids = runCatching { GlanceAppWidgetManager(context).getGlanceIds(TodayWidget::class.java) }.getOrDefault(emptyList())
            if (ids.isNotEmpty()) TodayWidget().updateAll(context)
        }
    }
}

/** "Everyone came" on the widget writes the same rows as the notification action (AC-11). */
class AllCameAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        context.applicationContext.container.repo.confirmAll(LocalDate.now())
        TodayWidget().update(context, glanceId)
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

