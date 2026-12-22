package com.otium.shared.theme

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween

/**
 * Shared motion tokens for Otium (Android & Desktop).
 * Designed for calm, crisp, tactile reading feedback without slow or distracting animations.
 */
object OtiumMotion {
    const val CHROME_DURATION_MS = 160
    const val CROSSFADE_DURATION_MS = 180
    const val COUNTER_DURATION_MS = 150
    const val PROGRESS_DURATION_MS = 280

    fun <T> tapSpring(): SpringSpec<T> = spring(
        stiffness = 650f,
        dampingRatio = 0.72f
    )

    fun <T> sheetSpring(): SpringSpec<T> = spring(
        stiffness = 420f,
        dampingRatio = 0.85f
    )

    fun <T> popSpring(): SpringSpec<T> = spring(
        stiffness = 520f,
        dampingRatio = Spring.DampingRatioMediumBouncy
    )

    fun <T> chromeTween(): TweenSpec<T> = tween(
        durationMillis = CHROME_DURATION_MS,
        easing = FastOutSlowInEasing
    )

    fun <T> crossfadeTween(): TweenSpec<T> = tween(
        durationMillis = CROSSFADE_DURATION_MS,
        easing = FastOutSlowInEasing
    )

    fun <T> progressTween(): TweenSpec<T> = tween(
        durationMillis = PROGRESS_DURATION_MS,
        easing = FastOutSlowInEasing
    )
}
