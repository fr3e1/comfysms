/*
 * Copyright (C) 2026 ComfySMS contributors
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
package dev.octoshrimpy.quik.media

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class ImageFitTest {

    @Test
    fun firstUsesLongerEdge() {
        assertEquals(ImageFit.Step(200, 90), ImageFit.first(100, 200))
        assertEquals(ImageFit.Step(100, 90), ImageFit.first(100, 100))
    }

    @Test
    fun firstCappedAtMaxEdge() {
        assertEquals(ImageFit.Step(2048, 90), ImageFit.first(3000, 1000))
        assertEquals(ImageFit.Step(2048, 90), ImageFit.first(2048, 2048))
    }

    @Test
    fun nextTargetNonPositiveIsNull() {
        assertNull(ImageFit.next(ImageFit.Step(1000, 90), 100000, 0))
        assertNull(ImageFit.next(ImageFit.Step(1000, 90), 100000, -1))
    }

    @Test
    fun nextQualityStep() {
        assertEquals(ImageFit.Step(1000, 80), ImageFit.next(ImageFit.Step(1000, 90), 100000, 60000))
        assertEquals(ImageFit.Step(1000, 70), ImageFit.next(ImageFit.Step(1000, 75), 100000, 60000))
        assertEquals(ImageFit.Step(1000, 70), ImageFit.next(ImageFit.Step(1000, 71), 100000, 60000))
    }

    @Test
    fun nextQualityStepRequiresRatio() {
        assertEquals(ImageFit.Step(671, 70), ImageFit.next(ImageFit.Step(1000, 70), 100000, 50000))
        assertEquals(ImageFit.Step(735, 75), ImageFit.next(ImageFit.Step(1000, 90), 100000, 59999))
    }

    @Test
    fun nextEdgeStep() {
        assertEquals(ImageFit.Step(671, 75), ImageFit.next(ImageFit.Step(1000, 90), 100000, 50000))
        assertEquals(ImageFit.Step(475, 75), ImageFit.next(ImageFit.Step(1000, 90), 100000, 25000))
        assertEquals(ImageFit.Step(320, 75), ImageFit.next(ImageFit.Step(400, 90), 100000, 10000))
        assertEquals(ImageFit.Step(671, 60), ImageFit.next(ImageFit.Step(1000, 60), 100000, 50000))
    }

    @Test
    fun nextQualityStepAtMinEdge() {
        assertEquals(ImageFit.Step(320, 75), ImageFit.next(ImageFit.Step(320, 90), 100000, 50000))
        assertEquals(ImageFit.Step(320, 40), ImageFit.next(ImageFit.Step(320, 50), 100000, 50000))
        assertEquals(ImageFit.Step(320, 40), ImageFit.next(ImageFit.Step(320, 45), 100000, 50000))
    }

    @Test
    fun nextNullWhenQualityLow() {
        assertNull(ImageFit.next(ImageFit.Step(320, 40), 100000, 50000))
        assertNull(ImageFit.next(ImageFit.Step(320, 30), 100000, 50000))
    }

    @Test fun preferredEdgeIsKeptWhileQualityCanDrop() {
        assertEquals(ImageFit.Step(1024, 75), ImageFit.next(ImageFit.Step(2048, 90), 900_000, 90_000))
        assertEquals(ImageFit.Step(1024, 60), ImageFit.next(ImageFit.Step(1024, 75), 400_000, 100_000))
        assertEquals(ImageFit.Step(1024, 50), ImageFit.next(ImageFit.Step(1024, 60), 400_000, 100_000))
        assertEquals(ImageFit.Step(486, 50), ImageFit.next(ImageFit.Step(1024, 50), 400_000, 100_000))
    }

    @Test fun stepsBackUpBetweenAFitAndAMiss() {
        assertEquals(ImageFit.Step(1536, 75), ImageFit.between(ImageFit.Step(1024, 75), ImageFit.Step(2048, 90)))
        assertEquals(ImageFit.Step(1024, 62), ImageFit.between(ImageFit.Step(1024, 50), ImageFit.Step(1024, 75)))
        assertNull(ImageFit.between(ImageFit.Step(1000, 70), ImageFit.Step(1050, 75)))
    }
}
