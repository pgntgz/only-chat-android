package dev.onlychat.app.ui.theme

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer

/**
 * MD3 spring motion tokens.
 * Standard specs are critically damped for crisp UI transitions;
 * expressive specs carry light bounce for tactile focal elements.
 */
object Motion {
    // Standard spatial
    fun <T> spatialFast(): SpringSpec<T> = spring(dampingRatio = 0.85f, stiffness = 900f)
    fun <T> spatialDefault(): SpringSpec<T> = spring(dampingRatio = 0.86f, stiffness = 460f)
    fun <T> spatialSlow(): SpringSpec<T> = spring(dampingRatio = 0.88f, stiffness = 260f)

    // Expressive spatial (bouncy focal elements: send button, FAB, chips, cards)
    fun <T> expressiveFast(): SpringSpec<T> = spring(dampingRatio = 0.65f, stiffness = 750f)
    fun <T> expressiveDefault(): SpringSpec<T> = spring(dampingRatio = 0.78f, stiffness = 360f)
    fun <T> expressiveSlow(): SpringSpec<T> = spring(dampingRatio = 0.82f, stiffness = 200f)

    // Effects (opacity, color) — no overshoot
    fun <T> effectsFast(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 1800f)
    fun <T> effectsDefault(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 900f)
    fun <T> effectsSlow(): SpringSpec<T> = spring(dampingRatio = 1f, stiffness = 450f)
}

/**
 * Subtle spring press-scale feedback for interactive surfaces, buttons, and cards.
 */
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    targetScale: Float = 0.96f
): Modifier = composed {
    val isPressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (isPressed) targetScale else 1f,
        animationSpec = Motion.expressiveFast(),
        label = "pressScale"
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
