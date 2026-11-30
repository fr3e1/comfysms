/*
 * Copyright (C) 2026 ComfySMS contributors.
 *
 * This file is part of ComfySMS, based on QUIK and QKSMS.
 *
 * ComfySMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * ComfySMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with ComfySMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.common.motion

import android.view.View
import android.view.ViewGroup
import android.view.ViewPropertyAnimator
import androidx.transition.AutoTransition
import androidx.transition.TransitionManager

/**
 * Fades and slides a view in. Disabled: cancels any running animation and sets the final state synchronously.
 */
fun View.animateAppear(
    policy: MotionPolicy,
    translateYDp: Float,
    startScale: Float = 1f,
    startDelay: Long = 0L,
    baseDuration: Long = Motion.DURATION_MEDIUM
) {
    animate().cancel()
    if (!policy.enabled()) {
        setFinalState()
        return
    }

    alpha = 0f
    translationY = translateYDp * resources.displayMetrics.density
    scaleX = startScale
    scaleY = startScale
    animate()
        .alpha(1f).translationY(0f).scaleX(1f).scaleY(1f)
        .setStartDelay(startDelay)
        .setDuration(policy.duration(baseDuration))
        .setInterpolator(MotionInterpolators.decelerate())
        .withLayer()
        .start()
}

/** Scales up and fades in a newly visible icon. Disabled: final state. */
fun View.morphIn(policy: MotionPolicy) {
    animate().cancel()
    if (!policy.enabled()) {
        setFinalState()
        return
    }

    alpha = 0f
    scaleX = Motion.MORPH_START_SCALE
    scaleY = Motion.MORPH_START_SCALE
    animate()
        .alpha(1f).scaleX(1f).scaleY(1f)
        .setStartDelay(0L)
        .setDuration(policy.duration(Motion.DURATION_SHORT))
        .setInterpolator(MotionInterpolators.decelerate())
        .withLayer()
        .start()
}

/** Animates the layout changes made after this call. Disabled: no-op. */
fun ViewGroup.beginStyleTransition(policy: MotionPolicy) {
    if (!policy.enabled()) return
    TransitionManager.beginDelayedTransition(
        this,
        AutoTransition().setDuration(policy.duration(Motion.DURATION_SHORT)).setInterpolator(MotionInterpolators.standard())
    )
}

private fun View.setFinalState() {
    alpha = 1f
    translationY = 0f
    scaleX = 1f
    scaleY = 1f
}
