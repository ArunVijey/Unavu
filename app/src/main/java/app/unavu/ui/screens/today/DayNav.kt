package app.unavu.ui.screens.today

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.unavu.R
import app.unavu.data.DATE
import app.unavu.data.today
import app.unavu.ui.pressScale
import app.unavu.ui.theme.LocalReducedMotion
import app.unavu.ui.theme.Motion
import app.unavu.ui.theme.U
import app.unavu.ui.theme.edge
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

/**
 * "↩ Today": an accent pill in the Today header while another day is open. Says what it does in words, so it can't be
 * mistaken for a refresh or undo icon.
 */
@Composable
fun TodayPill(onClick: () -> Unit) {
    val c = U.c
    val haptic = LocalHapticFeedback.current
    val desc = stringResource(R.string.d_back_to_today)
    val ink = c.onAcc
    Box(
        Modifier.heightIn(min = 48.dp).pressScale()
            .semantics(mergeDescendants = true) { contentDescription = desc }
            .clip(RoundedCornerShape(50))
            .clickable(role = Role.Button) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.height(40.dp).then(if (U.sketch) Modifier.edge(c.ink.copy(alpha = 0.7f), 20.dp, 1.4.dp, seed = 9) else Modifier).clip(RoundedCornerShape(50)).background(c.acc)
                .padding(start = 10.dp, end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // a return arrow: down-stroke, curve, then the head pointing back (left), drawn so it stays crisp
            Canvas(Modifier.size(16.dp)) {
                val w = size.width; val h = size.height
                val st = Stroke(width = w * 0.13f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                val p = Path().apply {
                    moveTo(w * 0.84f, h * 0.88f); lineTo(w * 0.84f, h * 0.62f)
                    quadraticTo(w * 0.84f, h * 0.36f, w * 0.56f, h * 0.36f); lineTo(w * 0.16f, h * 0.36f)
                    moveTo(w * 0.4f, h * 0.1f); lineTo(w * 0.14f, h * 0.36f); lineTo(w * 0.4f, h * 0.62f)
                }
                drawPath(p, ink, style = st)
            }
            Text(stringResource(R.string.v13_today_pill), style = U.t.label, fontWeight = FontWeight.Bold, color = ink, maxLines = 1)
        }
    }
}

/**
 * Swipe the hero sideways to move a day: right for the day before, left for the day after (never past today, where
 * the card only gives a little with resistance and springs back). The card follows the finger, leaves on the swipe
 * side and comes in from the other. TalkBack gets "Previous day" / "Next day" actions instead.
 */
fun Modifier.daySwipe(date: String, onDay: (String) -> Unit): Modifier = composed {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current
    val threshold = with(density) { 72.dp.toPx() }
    val flingVelocity = with(density) { 600.dp.toPx() }
    val current by rememberUpdatedState(date)
    val onDayNow by rememberUpdatedState(onDay)
    val prevLabel = stringResource(R.string.v13_prev_day)
    val nextLabel = stringResource(R.string.v13_next_day)
    fun shift(d: String, by: Long): String? = LocalDate.parse(d).plusDays(by).takeIf { !it.isAfter(LocalDate.now()) }?.format(DATE)

    this
        .semantics {
            customActions = listOfNotNull(
                CustomAccessibilityAction(prevLabel) { shift(current, -1)?.let(onDayNow); true },
                if (date < today()) CustomAccessibilityAction(nextLabel) { shift(current, 1)?.let(onDayNow); true } else null,
            )
        }
        .pointerInput(Unit) {
            val tracker = VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart = { tracker.resetTracking() },
                onDragCancel = { scope.launch { offset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) } },
                onDragEnd = {
                    val v = tracker.calculateVelocity().x
                    val dx = offset.value
                    // +1 = the day after (finger moved left), -1 = the day before
                    val dir = when {
                        dx < -threshold || (v < -flingVelocity && dx < 0) -> 1L
                        dx > threshold || (v > flingVelocity && dx > 0) -> -1L
                        else -> 0L
                    }
                    val target = if (dir != 0L) shift(current, dir) else null
                    scope.launch {
                        if (target == null) {
                            offset.animateTo(0f, spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow))
                            return@launch
                        }
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        val w = size.width.toFloat()
                        if (!reduced) offset.animateTo(-dir * w * 0.45f, tween(Motion.SHORT / 2, easing = Motion.Standard))
                        onDayNow(target)
                        if (reduced) { offset.snapTo(0f); return@launch }
                        offset.snapTo(dir * w * 0.3f)
                        offset.animateTo(0f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                    }
                },
            ) { change, dx ->
                tracker.addPosition(change.uptimeMillis, change.position)
                change.consume()
                // past today there is nothing to show: heavy resistance instead of a dead stop
                val towardFuture = offset.value + dx < 0
                val k = if (towardFuture && current >= today()) 0.25f else 1f
                scope.launch { offset.snapTo(offset.value + dx * k) }
            }
        }
        .graphicsLayer {
            translationX = offset.value
            alpha = 1f - (abs(offset.value) / size.width.coerceAtLeast(1f)).coerceIn(0f, 0.6f)
        }
}
