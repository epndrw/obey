package com.obey.app.launcher

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs

enum class HomeGesture {
    SwipeLeft,
    SwipeRight,
    SwipeUp,
    SwipeDown,
    DoubleTap,
}

private val MIN_SWIPE_DISTANCE = 56.dp
private val MIN_SWIPE_VELOCITY = 240.dp

/**
 * All five home-screen gestures in a SINGLE pointer detector.
 *
 * Doing this in one place rather than stacking separate tap/drag detectors means
 * there is exactly one decision point for "is this a scroll or a swipe", so the
 * gestures can't fight the app list underneath: we only consume the pointer once
 * movement has passed touch slop, and taps fall through untouched.
 *
 * A gesture fires if it travelled far enough OR was flicked fast enough, so
 * short sharp flicks feel responsive without long slow drags misfiring.
 */
fun Modifier.homeGestures(
    enabled: Boolean = true,
    onGesture: (HomeGesture) -> Unit,
): Modifier = if (!enabled) this else pointerInput(Unit) {
    val touchSlop = viewConfiguration.touchSlop
    val doubleTapTimeout = viewConfiguration.doubleTapTimeoutMillis
    val minDistance = MIN_SWIPE_DISTANCE.toPx()
    val minVelocity = MIN_SWIPE_VELOCITY.toPx()

    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val velocityTracker = VelocityTracker()
        velocityTracker.addPosition(down.uptimeMillis, down.position)

        var travelled = Offset.Zero
        var isDragging = false

        while (true) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break

            travelled += change.positionChange()
            velocityTracker.addPosition(change.uptimeMillis, change.position)

            if (!isDragging && travelled.getDistance() > touchSlop) {
                isDragging = true
            }
            // Only claim the pointer once this is definitely a drag, so taps and
            // short scrolls still reach the children.
            if (isDragging) change.consume()
        }

        if (isDragging) {
            resolveSwipe(
                travelled = travelled,
                velocity = velocityTracker.calculateVelocity(),
                minDistance = minDistance,
                minVelocity = minVelocity,
            )?.let(onGesture)
        } else {
            // A tap. It's only interesting if a second one follows quickly.
            val secondTap = withTimeoutOrNull(doubleTapTimeout) {
                awaitFirstDown(requireUnconsumed = false)
            }
            if (secondTap != null) onGesture(HomeGesture.DoubleTap)
        }
    }
}

/**
 * Pick the dominant axis, then require either enough distance or enough speed.
 * Note y grows downward on Android, so a positive y delta is a downward swipe.
 */
private fun resolveSwipe(
    travelled: Offset,
    velocity: Velocity,
    minDistance: Float,
    minVelocity: Float,
): HomeGesture? {
    val horizontal = abs(travelled.x)
    val vertical = abs(travelled.y)

    return if (horizontal > vertical) {
        val decisive = horizontal >= minDistance || abs(velocity.x) >= minVelocity
        when {
            !decisive -> null
            travelled.x > 0 -> HomeGesture.SwipeRight
            else -> HomeGesture.SwipeLeft
        }
    } else {
        val decisive = vertical >= minDistance || abs(velocity.y) >= minVelocity
        when {
            !decisive -> null
            travelled.y > 0 -> HomeGesture.SwipeDown
            else -> HomeGesture.SwipeUp
        }
    }
}
