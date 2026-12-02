@file:Suppress("ktlint:standard:function-naming")

package com.cibi.money.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.delay

// Motion rules for the app, following Apple's fluid-interface guidance:
// critically damped springs everywhere (they start from the current value, so they can be
// interrupted), a small bounce only as a reward for a tap, and every transition moving along
// the same path it came from. Compose honours the system "remove animations" setting.

/** Rows that appear in place: height and opacity together, growing from the top edge. */
@Composable
fun Reveal(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically(Apple.settle(), expandFrom = Alignment.Top) + fadeIn(Apple.settle()),
        exit = shrinkVertically(Apple.settle(), shrinkTowards = Alignment.Top) + fadeOut(Apple.settle()),
    ) { content() }
}

/** A number that rolls up when it grows and down when it shrinks, like a counter. */
@Composable
fun AnimatedCount(
    value: Int,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    fontWeight: FontWeight? = null,
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            val up = targetState > initialState
            (slideInVertically(Apple.settle()) { height -> if (up) height else -height } + fadeIn(Apple.settle()))
                .togetherWith(slideOutVertically(Apple.settle()) { height -> if (up) -height else height } + fadeOut(Apple.settle()))
                .using(SizeTransform(clip = true))
        },
        label = "count",
    ) { number -> Text(number.toString(), style = style, color = color, fontWeight = fontWeight) }
}

/**
 * Swaps content in place (another day, another month) with a short slide in the direction
 * of travel plus a fade. A quarter-width offset keeps it calm.
 */
fun <S> AnimatedContentTransitionScope<S>.slideAlong(forward: Boolean): ContentTransform =
    (slideInHorizontally(Apple.settle()) { width -> if (forward) width / 4 else -width / 4 } + fadeIn(Apple.settle()))
        .togetherWith(slideOutHorizontally(Apple.settle()) { width -> if (forward) -width / 4 else width / 4 } + fadeOut(Apple.settle()))

/** iOS push: the new page slides in from the trailing edge while the old one drifts back. Pop reverses it. */
fun <S> AnimatedContentTransitionScope<S>.push(forward: Boolean): ContentTransform =
    if (forward) {
        slideInHorizontally(Apple.settle()) { it }
            .togetherWith(slideOutHorizontally(Apple.settle()) { -it / 3 } + fadeOut(Apple.settle()))
    } else {
        (slideInHorizontally(Apple.settle()) { -it / 3 } + fadeIn(Apple.settle()))
            .togetherWith(slideOutHorizontally(Apple.settle()) { it })
    }

/**
 * A 0..1 fill that grows from empty the first time it is shown, then follows later changes.
 * [delayMillis] staggers several fills so they read as one sequence.
 */
@Composable
fun rememberFill(
    target: Float,
    delayMillis: Long = 0,
): Float {
    val fill = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (fill.value == 0f && delayMillis > 0) delay(delayMillis)
        fill.animateTo(target, spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessLow))
    }
    return fill.value
}

/**
 * Scale for a small "pop" when [active] turns on: a quick overshoot that settles, used as a
 * reward for completing something. Never plays on first composition.
 */
@Composable
fun rememberPop(
    active: Boolean,
    key: Any? = null,
): Float {
    // [key] ties the animation to one item, so a list that shifts doesn't replay it on another.
    val scale = remember(key) { Animatable(1f) }
    val first = remember(key) { booleanArrayOf(true) }
    LaunchedEffect(active, key) {
        if (first[0]) {
            first[0] = false
            return@LaunchedEffect
        }
        if (active) {
            scale.animateTo(1.18f, spring(stiffness = Spring.StiffnessHigh))
            scale.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMedium))
        }
    }
    return scale.value
}
