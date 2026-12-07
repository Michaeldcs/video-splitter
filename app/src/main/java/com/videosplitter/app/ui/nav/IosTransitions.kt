package com.videosplitter.app.ui.nav

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry

/**
 * iOS UINavigationController-style push/pop, implemented in Compose:
 * the new screen slides in from the right edge over the old one, the old screen moves a third
 * of the way left and dims (parallax). Pop is the exact reverse. On Android 14+ the system back
 * gesture drives these transitions interactively (predictive back), like the iOS edge swipe.
 */
object IosTransitions {
    /** Close to UIKit's navigation curve. */
    val IosEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    private const val DURATION = 460

    val push: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(tween(DURATION, easing = IosEase)) { full -> full }
    }
    val pushExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(tween(DURATION, easing = IosEase)) { full -> -full / 3 } +
            fadeOut(tween(DURATION, easing = IosEase), targetAlpha = 0.55f)
    }
    val popEnter: AnimatedContentTransitionScope<NavBackStackEntry>.() -> EnterTransition = {
        slideInHorizontally(tween(DURATION, easing = IosEase)) { full -> -full / 3 } +
            fadeIn(tween(DURATION, easing = IosEase), initialAlpha = 0.55f)
    }
    val popExit: AnimatedContentTransitionScope<NavBackStackEntry>.() -> ExitTransition = {
        slideOutHorizontally(tween(DURATION, easing = IosEase)) { full -> full }
    }

    /** Modal-style zoom used when the home appears after the splash. */
    val zoomIn: EnterTransition = scaleIn(tween(520, easing = IosEase), initialScale = 0.92f) + fadeIn(tween(420))
    val zoomOut: ExitTransition = scaleOut(tween(420, easing = IosEase), targetScale = 1.08f) + fadeOut(tween(320))
}
