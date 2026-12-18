package com.kaamwalikhata.app.ui

import android.graphics.BitmapFactory
import android.provider.Settings
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role as SemanticsRole
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kaamwalikhata.app.R
import com.kaamwalikhata.app.data.PersonEntity
import com.kaamwalikhata.app.data.Role
import com.kaamwalikhata.app.ui.theme.Khata
import com.kaamwalikhata.app.ui.theme.inkOn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

/** Snackbar with Undo for 5 seconds (spec S3). */
class UndoBar(val host: SnackbarHostState, private val scope: CoroutineScope, private val undoLabel: String) {
    fun show(message: String, undo: (suspend () -> Unit)? = null) {
        scope.launch {
            host.currentSnackbarData?.dismiss()
            val result = withTimeoutOrNull(5_000) {
                host.showSnackbar(
                    message = message,
                    actionLabel = if (undo != null) undoLabel else null,
                    duration = SnackbarDuration.Indefinite,
                )
            }
            if (result == null) host.currentSnackbarData?.dismiss()
            if (result == SnackbarResult.ActionPerformed) undo?.invoke()
        }
    }
}

val LocalUndo = staticCompositionLocalOf<UndoBar?> { null }

@Composable
fun ProvideUndo(host: SnackbarHostState, scope: CoroutineScope, content: @Composable () -> Unit) {
    val label = stringResource(R.string.undo)
    val bar = remember(host, scope, label) { UndoBar(host, scope, label) }
    CompositionLocalProvider(LocalUndo provides bar, content = content)
}

/** True when the system "Remove animations" setting is on. */
@Composable
fun animationsOff(): Boolean {
    val ctx = LocalContext.current
    return remember {
        Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

@Composable
fun tick(): () -> Unit {
    val h = LocalHapticFeedback.current
    return { h.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
}

@Composable
fun thump(): () -> Unit {
    val h = LocalHapticFeedback.current
    return { h.performHapticFeedback(HapticFeedbackType.LongPress) }
}

fun roleColor(role: Role): Color = when (role) {
    Role.MAID -> Color(0xFFE88B6A)
    Role.COOK -> Color(0xFFF4A300)
    Role.DRIVER -> Color(0xFF3D7BE0)
    Role.NANNY -> Color(0xFFD873A8)
    Role.CLEANER -> Color(0xFF2EA39C)
    Role.GARDENER -> Color(0xFF5AA454)
    Role.WATCHMAN -> Color(0xFF6E6AC9)
    Role.OTHER_HELPER -> Color(0xFF8D99A6)
    Role.MILK -> Color(0xFF7FB8E6)
    Role.NEWSPAPER -> Color(0xFF9C8F80)
    Role.WATER -> Color(0xFF4FB3D9)
    Role.FLOWERS -> Color(0xFFF08A5D)
    Role.OTHER_VENDOR -> Color(0xFFB08968)
}

@Composable
fun Avatar(person: PersonEntity, size: Dp = 52.dp) {
    val bitmap = remember(person.photoUri) {
        person.photoUri?.let { path ->
            runCatching { BitmapFactory.decodeFile(File(path).path)?.asImageBitmap() }.getOrNull()
        }
    }
    val bg = roleColor(person.role)
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(bg.copy(alpha = 0.22f))
            .border(2.dp, bg.copy(alpha = 0.55f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (bitmap != null) {
            Image(bitmap, null, Modifier.size(size), contentScale = ContentScale.Crop)
        } else {
            Text(person.role.emoji, fontSize = (size.value * 0.46f).sp)
        }
    }
}

enum class Mark { PRESENT, ABSENT, HALF }

/**
 * Three-way pill toggle: Aaya / Nahi aaya / Aadha din. [auto] shows Aaya lightly filled
 * with the word "auto". The thumb slides with a spring (dampingRatio 0.7).
 */
@Composable
fun AttendanceToggle(selected: Mark?, auto: Boolean, onSelect: (Mark) -> Unit, modifier: Modifier = Modifier) {
    val c = Khata.colors
    val labels = listOf(
        Mark.PRESENT to stringResource(R.string.present),
        Mark.ABSENT to stringResource(R.string.absent),
        Mark.HALF to stringResource(R.string.half_day),
    )
    val autoWord = stringResource(R.string.auto)
    val index = when (selected) { Mark.PRESENT, null -> 0; Mark.ABSENT -> 1; Mark.HALF -> 2 }
    val pos by animateFloatAsState(
        index.toFloat(),
        spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "thumb",
    )
    val thumbColor by animateColorAsState(
        when (selected) {
            Mark.PRESENT, null -> c.present
            Mark.ABSENT -> c.absent
            Mark.HALF -> c.halfDay
        },
        tween(250),
        label = "thumbColor",
    )
    val tap = tick()
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceVariant),
    ) {
        val w = maxWidth / 3
        if (selected != null) Box(
            Modifier
                .offset(x = w * pos)
                .width(w)
                .heightIn(min = 56.dp)
                .padding(4.dp)
                .clip(RoundedCornerShape(50))
                .background(if (auto && selected == Mark.PRESENT) thumbColor.copy(alpha = 0.28f) else thumbColor)
                .fillMaxHeight(),
        )
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { (mark, label) ->
                val isSel = mark == selected
                val textColor = when {
                    isSel && !(auto && mark == Mark.PRESENT) -> inkOn(thumbColor)
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(RoundedCornerShape(50))
                        .semantics(mergeDescendants = true) { this.selected = isSel }
                        .clickable(role = SemanticsRole.RadioButton) { tap(); onSelect(mark) },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            label,
                            color = textColor,
                            style = MaterialTheme.typography.labelLarge,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            modifier = Modifier.padding(horizontal = 4.dp),
                        )
                        if (isSel && auto && mark == Mark.PRESENT) {
                            Text(autoWord, color = textColor.copy(alpha = 0.7f), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

/** − quantity + stepper; the number rolls when it changes. */
@Composable
fun QtyStepper(valueMilli: Int, stepMilli: Int, onChange: (Int) -> Unit, modifier: Modifier = Modifier) {
    val tap = tick()
    val less = stringResource(R.string.decrease)
    val more = stringResource(R.string.increase)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalIconButton(
            onClick = { tap(); onChange((valueMilli - stepMilli).coerceAtLeast(0)) },
            enabled = valueMilli > 0,
            modifier = Modifier.size(56.dp),
        ) { Icon(Icons.Filled.Remove, less) }
        androidx.compose.animation.AnimatedContent(
            targetState = valueMilli,
            transitionSpec = {
                val up = targetState > initialState
                (androidx.compose.animation.slideInVertically { if (up) it else -it } + androidx.compose.animation.fadeIn())
                    .togetherWith(androidx.compose.animation.slideOutVertically { if (up) -it else it } + androidx.compose.animation.fadeOut())
            },
            label = "qty",
        ) { v ->
            Text(
                qty(v.toLong()),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.width(64.dp),
                textAlign = TextAlign.Center,
            )
        }
        FilledTonalIconButton(
            onClick = { tap(); onChange((valueMilli + stepMilli).coerceAtMost(50_000)) },
            modifier = Modifier.size(56.dp),
        ) { Icon(Icons.Filled.Add, more) }
    }
}

private infix fun androidx.compose.animation.EnterTransition.togetherWith(exit: androidx.compose.animation.ExitTransition) =
    androidx.compose.animation.ContentTransform(this, exit)

/** Ring showing the days of the month recorded. */
@Composable
fun MonthRing(done: Int, total: Int, size: Dp = 56.dp) {
    val target = if (total == 0) 0f else done.toFloat() / total
    val anim = remember { Animatable(target) }
    LaunchedEffect(target) { anim.animateTo(target, tween(500)) }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val fill = Khata.colors.marigold
    val label = stringResource(R.string.ring_label, done, total)
    Box(Modifier.size(size).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 6.dp.toPx()
            drawArc(track, 0f, 360f, false, style = Stroke(stroke), topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke))
            drawArc(fill, -90f, 360f * anim.value, false, style = Stroke(stroke, cap = StrokeCap.Round),
                topLeft = Offset(stroke / 2, stroke / 2),
                size = androidx.compose.ui.geometry.Size(this.size.width - stroke, this.size.height - stroke))
        }
        Text("$done", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

/** ‹ label › switcher used for days and months. */
@Composable
fun Switcher(
    label: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    nextEnabled: Boolean,
    prevDesc: String,
    nextDesc: String,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrev, modifier = Modifier.size(56.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, prevDesc)
        }
        Text(
            label,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        IconButton(onClick = onNext, enabled = nextEnabled, modifier = Modifier.size(56.dp)) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, nextDesc)
        }
        trailing()
    }
}

@Composable
fun KCard(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surface, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = color,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp,
        content = content,
    )
}

/** A label and an amount on one line, used in the pay breakdown and summaries. */
@Composable
fun AmountLine(
    label: String,
    amount: String,
    modifier: Modifier = Modifier,
    note: String? = null,
    strong: Boolean = false,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
            if (note != null) {
                Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            amount,
            style = (if (strong) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium).copy(fontFeatureSettings = "tnum"),
            color = color,
        )
    }
}

@Composable
fun BigAmount(paise: Long, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) {
    Text(
        rupees(paise),
        modifier = modifier,
        style = MaterialTheme.typography.displayMedium.copy(fontFeatureSettings = "tnum"),
        color = color,
    )
}

@Composable
fun StatusDot(color: Color, outlined: Boolean = false, size: Dp = 10.dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .then(if (outlined) Modifier.border(2.dp, color, CircleShape) else Modifier.background(color)),
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 16.dp, bottom = 8.dp),
    )
}
