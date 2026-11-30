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
package dev.octoshrimpy.quik.feature.conversations

import androidx.recyclerview.widget.DefaultItemAnimator
import androidx.recyclerview.widget.RecyclerView
import dev.octoshrimpy.quik.util.Preferences
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Icons the swipe background can show; mapped to drawables by the touch callback. */
enum class SwipeIcon { ARCHIVE, DELETE, BLOCK, CALL, READ, UNREAD, SPEAK }

/** Pure helpers for the swipe reveal (no timed animation: everything follows the swipe distance). */
object SwipeVisuals {

    /** Fraction of the item width at which ItemTouchHelper commits a swipe (its default threshold). */
    const val COMMIT_FRACTION = 0.5f

    /** Preferences.SWIPE_ACTION_* -> icon; NONE and unknown values have no icon. */
    fun iconFor(action: Int): SwipeIcon? = when (action) {
        Preferences.SWIPE_ACTION_ARCHIVE -> SwipeIcon.ARCHIVE
        Preferences.SWIPE_ACTION_DELETE -> SwipeIcon.DELETE
        Preferences.SWIPE_ACTION_BLOCK -> SwipeIcon.BLOCK
        Preferences.SWIPE_ACTION_CALL -> SwipeIcon.CALL
        Preferences.SWIPE_ACTION_READ -> SwipeIcon.READ
        Preferences.SWIPE_ACTION_UNREAD -> SwipeIcon.UNREAD
        Preferences.SWIPE_ACTION_SPEAK -> SwipeIcon.SPEAK
        else -> null
    }

    /** Which directions are swipeable: bit mask of androidx ItemTouchHelper.RIGHT (8) / LEFT (4). */
    fun swipeDirs(rightAction: Int, leftAction: Int, rightFlag: Int, leftFlag: Int): Int =
        (if (rightAction == Preferences.SWIPE_ACTION_NONE) 0 else rightFlag) or
                (if (leftAction == Preferences.SWIPE_ACTION_NONE) 0 else leftFlag)

    /** 0..1: how far the swipe is towards the commit threshold. */
    fun progress(dX: Float, itemWidth: Int): Float {
        if (itemWidth <= 0) return 0f
        return min(1f, max(0f, abs(dX) / (itemWidth * COMMIT_FRACTION)))
    }

    /** Icon alpha 0..255: invisible for the first 20 % of progress, fully visible from 60 %. */
    fun iconAlpha(progress: Float): Int {
        val t = min(1f, max(0f, (progress - 0.2f) / 0.4f))
        return (t * 255f).roundToInt()
    }

    /** Linear ARGB blend: t = 0 gives [from], t = 1 gives [to]. */
    fun blend(from: Int, to: Int, t: Float): Int {
        val f = min(1f, max(0f, t))
        fun ch(shift: Int): Int {
            val a = (from ushr shift) and 0xFF
            val b = (to ushr shift) and 0xFF
            return (a + (b - a) * f).roundToInt()
        }
        return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }
}

/** Display options of the conversation list that depend only on preference values. */
object ListDisplay {
    const val ROUNDED_SQUARE_CORNER_DP = 12f

    /** Drops entries that are no longer valid (e.g. Realm rows deleted by a sync) so they are never read. */
    fun <T> keepValid(items: List<T>, isValid: (T) -> Boolean): List<T> = items.filter(isValid)

    /** Ids whose scheduled badge flipped between two sets (symmetric difference). */
    fun changedIds(old: Set<Long>, new: Set<Long>): Set<Long> = (old - new) + (new - old)

    fun showAvatar(avatarsInList: Boolean): Boolean = avatarsInList

    /** Corner radius in dp for the avatar shape, or null for a circle (also for unknown values). */
    fun avatarCornerDp(shape: Int): Float? =
        if (shape == Preferences.AVATAR_SHAPE_ROUNDED_SQUARE) ROUNDED_SQUARE_CORNER_DP else null
}

/**
 * Decides which rows play the appear animation: only those bound during the very first layout pass after the first
 * non-empty data set, and each id at most once. The window is closed by [onFirstDraw], never by a timer.
 */
class ListAppearTracker {
    private var open = false
    private var consumed = false
    private val seen = HashSet<Long>()

    /** True while rows may animate (the adapter uses it to register the one-shot pre-draw listener). */
    val isOpen: Boolean get() = open

    /** Returns true when this call opened the window. */
    fun onDataDelivered(loaded: Boolean, size: Int): Boolean {
        if (consumed || open || !loaded || size <= 0) return false
        open = true
        return true
    }

    fun shouldAnimate(id: Long): Boolean = open && seen.add(id)

    fun onFirstDraw() {
        if (!open) return
        open = false
        consumed = true
    }

}

/**
 * Default item animator that skips add/remove animations while [suppress] is true (first-load appear window, reduce
 * motion). Everything else (moves, in-place changes) keeps the library behaviour.
 */
class ListItemAnimator(private val suppress: () -> Boolean) : DefaultItemAnimator() {

    override fun animateAdd(holder: RecyclerView.ViewHolder): Boolean {
        if (!suppress()) return super.animateAdd(holder)
        dispatchAddFinished(holder)
        return false
    }

    override fun animateRemove(holder: RecyclerView.ViewHolder): Boolean {
        if (!suppress()) return super.animateRemove(holder)
        dispatchRemoveFinished(holder)
        return false
    }
}
