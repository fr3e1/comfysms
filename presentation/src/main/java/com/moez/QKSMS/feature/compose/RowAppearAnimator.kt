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
package dev.octoshrimpy.quik.feature.compose

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.animation.PropertyValuesHolder
import android.view.View
import dev.octoshrimpy.quik.common.motion.MotionInterpolators

/**
 * Slide/scale-in of a new message row, run on animators of its own.
 *
 * Never use View.animate() on a RecyclerView row: the ItemAnimator owns it. Cancelling it from
 * onBindViewHolder ends the ItemAnimator's animation in the middle of a layout pass, which removes the
 * scrapped row from the list and crashes with "Called attach on a child which is not detached".
 * Fading is left to the ItemAnimator for the same reason: it drives alpha.
 */
class RowAppearAnimator {

    // entries leave as soon as their animator ends or is cancelled
    private val running = HashMap<View, Pair<Long, Animator>>()

    fun start(view: View, messageId: Long, translateYPx: Float, startScale: Float, durationMillis: Long) {
        running[view]?.second?.cancel()

        val animator = ObjectAnimator.ofPropertyValuesHolder(
            view,
            PropertyValuesHolder.ofFloat(View.TRANSLATION_Y, translateYPx, 0f),
            PropertyValuesHolder.ofFloat(View.SCALE_X, startScale, 1f),
            PropertyValuesHolder.ofFloat(View.SCALE_Y, startScale, 1f)
        )
        animator.duration = durationMillis
        animator.interpolator = MotionInterpolators.decelerate()
        animator.addListener(object : AnimatorListenerAdapter() {
            // also runs after a cancel: the row is left at rest
            override fun onAnimationEnd(animation: Animator) {
                running.remove(view)
                view.translationY = 0f
                view.scaleX = 1f
                view.scaleY = 1f
            }
        })

        // the first frame only comes after this layout pass: set it now so the row never flashes in place
        view.translationY = translateYPx
        view.scaleX = startScale
        view.scaleY = startScale
        running[view] = messageId to animator
        animator.start()
    }

    /** For every other bind: stops an animation left over from another message that used this row. */
    fun bind(view: View, messageId: Long) {
        running[view]?.takeIf { it.first != messageId }?.second?.cancel()
    }
}
