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
package dev.octoshrimpy.quik.feature.chatbackground

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class BackgroundCropTest {

    @Test fun renderSizePortraitCapsLongEdge() {
        assertEquals(Pair(486, 1080), BackgroundCrop.renderSize(1080, 2400))
        assertEquals(Pair(540, 1080), BackgroundCrop.renderSize(1440, 2880))
    }

    @Test fun renderSizeLandscape() {
        assertEquals(Pair(1080, 486), BackgroundCrop.renderSize(2400, 1080))
    }

    @Test fun renderSizeBelowCapIsKept() {
        assertEquals(Pair(720, 1000), BackgroundCrop.renderSize(720, 1000))
        assertEquals(Pair(1080, 1080), BackgroundCrop.renderSize(1080, 1080))
    }

    @Test fun renderSizeKeepsAspectAndMinimumOne() {
        val (w, h) = BackgroundCrop.renderSize(1000, 4000)
        assertEquals(1000.0 / 4000, w.toDouble() / h, 0.005)
        assertEquals(Pair(1, 1), BackgroundCrop.renderSize(0, -3))
        val thin = BackgroundCrop.renderSize(1, 100000)
        assertEquals(1, thin.first)
        assertEquals(1080, thin.second)
    }

    private fun aspect(r: CropRect) = (r.right - r.left).toDouble() / (r.bottom - r.top)

    @Test fun zoomOneCentredFillsTheLimitingSide() {
        val r = BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 0.5f, 0.5f, 1f)
        assertEquals(1000, r.bottom - r.top)
        assertEquals(500, r.right - r.left)
        assertEquals(750, r.left)
        assertEquals(0.5, aspect(r), 0.01)
    }

    @Test fun zoomThreeIsAThirdTheSize() {
        val r = BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 0.5f, 0.5f, 3f)
        assertEquals(167, r.right - r.left)
        assertEquals(333, r.bottom - r.top)
        assertEquals(0.5, aspect(r), 0.01)
    }

    @Test fun zoomIsClamped() {
        assertEquals(BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 0.5f, 0.5f, 3f),
            BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 0.5f, 0.5f, 10f))
        assertEquals(BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 0.5f, 0.5f, 1f),
            BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 0.5f, 0.5f, 0.2f))
    }

    @Test fun focusAtTheEdgesStaysInside() {
        for (zoom in listOf(1f, 2f, 3f)) {
            for (fx in listOf(-1f, 0f, 1f, 2f)) for (fy in listOf(-1f, 0f, 1f, 2f)) {
                val r = BackgroundCrop.sourceRect(1500, 2000, 540, 1080, fx, fy, zoom)
                assertTrue(r.left >= 0 && r.top >= 0 && r.right <= 1500 && r.bottom <= 2000)
                assertTrue(r.right > r.left && r.bottom > r.top)
            }
        }
        val left = BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 0f, 0.5f, 1f)
        assertEquals(0, left.left)
        val right = BackgroundCrop.sourceRect(2000, 1000, 500, 1000, 1f, 0.5f, 1f)
        assertEquals(2000, right.right)
    }

    @Test fun onePixelImage() {
        assertEquals(CropRect(0, 0, 1, 1), BackgroundCrop.sourceRect(1, 1, 486, 1080, 0.5f, 0.5f, 3f))
        assertEquals(CropRect(0, 0, 1, 1), BackgroundCrop.sourceRect(1, 1, 1, 1, 1f, 1f, 1f))
    }

    @Test fun panDirectionFollowsTheFinger() {
        // dragging right moves the visible window left over the image: the focus decreases
        val (x, y) = BackgroundCrop.panFocus(0.5f, 0.5f, 100f, 0f, 2000, 1000, 500, 1000, 1f)
        assertTrue(x < 0.5f)
        assertEquals(0.5f, y, 0f)
        val (x2, y2) = BackgroundCrop.panFocus(0.5f, 0.5f, 0f, -200f, 1000, 2000, 500, 1000, 1f)
        assertEquals(0.5f, x2, 0f)
        assertTrue(y2 > 0.5f)
    }

    @Test fun panAmountMatchesTheWindow() {
        // image 2000x1000, window 500x1000 shown on a 500 px wide preview: 1 px = 1 image px
        val (x, _) = BackgroundCrop.panFocus(0.5f, 0.5f, 100f, 0f, 2000, 1000, 500, 1000, 1f)
        assertEquals(0.5f - 100f / 2000f, x, 1e-4f)
        // zoom 2 halves the window, so the same drag moves half as far
        val (x2, _) = BackgroundCrop.panFocus(0.5f, 0.5f, 100f, 0f, 2000, 1000, 500, 1000, 2f)
        assertTrue(abs((0.5f - x2) - 50f / 2000f) < 1e-4f)
    }

    @Test fun panIsClampedAndSurvivesDegenerateInput() {
        val (x, y) = BackgroundCrop.panFocus(0.1f, 0.9f, 100000f, -100000f, 2000, 1000, 500, 1000, 1f)
        assertEquals(0f, x, 0f)
        assertEquals(1f, y, 0f)
        assertEquals(Pair(0.3f, 0.7f), BackgroundCrop.panFocus(0.3f, 0.7f, 10f, 10f, 0, 0, 0, 0, 1f))
    }
}
