/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.common

import android.animation.Animator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import com.bluelinelabs.conductor.ControllerChangeHandler
import com.bluelinelabs.conductor.changehandler.AnimatorChangeHandler
import dev.octoshrimpy.quik.common.motion.Motion
import dev.octoshrimpy.quik.common.motion.MotionInterpolators

/**
 * Shared-axis (X) screen transition: the incoming screen slides in by [Motion.SCREEN_SLIDE_DP] while fading in, the
 * outgoing one slides out the same way. With [animationsEnabled] false the final state is applied directly and every
 * animator has an explicit duration of 0, so the handler never falls back to a default duration.
 *
 * Conductor re-creates handlers reflectively from [saveToBundle]/[restoreFromBundle], so the no-arg constructor must
 * exist and the flag is persisted.
 */
class QkChangeHandler @JvmOverloads constructor(
    private var animationsEnabled: Boolean = true
) : AnimatorChangeHandler(durationFor(animationsEnabled), true) {

    companion object {
        internal const val KEY_ANIMATIONS_ENABLED = "comfy.animationsEnabled"

        /** Duration handed to the Conductor base class: 0 when animations are off, DURATION_LONG otherwise. */
        internal fun durationFor(animationsEnabled: Boolean): Long =
            Motion.duration(Motion.DURATION_LONG, animationsEnabled)
    }

    override fun getAnimator(
        container: ViewGroup,
        from: View?,
        to: View?,
        isPush: Boolean,
        toAddedToContainer: Boolean
    ): Animator {
        val animatorSet = AnimatorSet()

        if (!animationsEnabled) {
            // Final state first, then zero-length animators to the same values
            to?.let {
                it.translationX = 0f
                it.alpha = 1f
                animatorSet.play(ObjectAnimator.ofFloat(it, View.TRANSLATION_X, 0f))
                    .with(ObjectAnimator.ofFloat(it, View.ALPHA, 1f))
            }
            from?.let {
                resetFromView(it)
                animatorSet.play(ObjectAnimator.ofFloat(it, View.TRANSLATION_X, 0f))
                    .with(ObjectAnimator.ofFloat(it, View.ALPHA, 1f))
            }
            animatorSet.setDuration(0L)
            return animatorSet
        }

        animatorSet.interpolator = MotionInterpolators.standard()
        animatorSet.duration = durationFor(true)

        val slide = Motion.SCREEN_SLIDE_DP * container.resources.displayMetrics.density
        val direction = if (isPush) 1f else -1f

        if (to != null) {
            // Allow this to have a nice transition when coming off an aborted push animation
            val start = if (isPush) slide else -slide + (from?.translationX ?: 0f)
            animatorSet.play(ObjectAnimator.ofFloat(to, View.TRANSLATION_X, start, 0f))
                .with(ObjectAnimator.ofFloat(to, View.ALPHA, 0f, 1f))
        }
        if (from != null) {
            animatorSet.play(ObjectAnimator.ofFloat(from, View.TRANSLATION_X, -slide * direction))
                .with(ObjectAnimator.ofFloat(from, View.ALPHA, 0f))
        }

        return animatorSet
    }

    override fun resetFromView(from: View) {
        from.translationX = 0f
        from.translationZ = 0f
        from.alpha = 1f
    }

    override fun saveToBundle(bundle: Bundle) {
        super.saveToBundle(bundle)
        bundle.putBoolean(KEY_ANIMATIONS_ENABLED, animationsEnabled)
    }

    override fun restoreFromBundle(bundle: Bundle) {
        super.restoreFromBundle(bundle)
        animationsEnabled = bundle.getBoolean(KEY_ANIMATIONS_ENABLED, true)
    }

    override fun copy(): ControllerChangeHandler {
        return QkChangeHandler(animationsEnabled)
    }

}
