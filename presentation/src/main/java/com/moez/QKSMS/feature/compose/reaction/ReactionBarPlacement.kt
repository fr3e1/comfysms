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
package dev.octoshrimpy.quik.feature.compose.reaction

/** Where the reaction bar goes, in window pixels. */
object ReactionBarPlacement {

    data class Placement(val above: Boolean, val y: Int)

    fun place(anchorTop: Int, anchorBottom: Int, barHeight: Int, minTop: Int, maxBottom: Int, gap: Int): Placement {
        val a = anchorTop - gap - barHeight
        if (a >= minTop) return Placement(true, a)
        val b = anchorBottom + gap
        if (b + barHeight <= maxBottom) return Placement(false, b)
        return Placement(true, a.coerceIn(minTop, maxOf(minTop, maxBottom - barHeight)))
    }

    fun x(anchorCenterX: Int, barWidth: Int, windowWidth: Int, margin: Int): Int =
        (anchorCenterX - barWidth / 2).coerceIn(margin, maxOf(margin, windowWidth - barWidth - margin))

}
