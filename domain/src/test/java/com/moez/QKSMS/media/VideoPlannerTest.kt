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

class VideoPlannerTest {

    private val source = VideoPlanner.Source(1280, 720, 10000, 30f, true)

    @Test
    fun planWithAudio() {
        assertEquals(VideoPlanner.Plan(672000, 64000, 360, 30), VideoPlanner.plan(source, 1_000_000))
    }

    @Test
    fun planWithoutAudio() {
        assertEquals(VideoPlanner.Plan(736000, 0, 480, 30), VideoPlanner.plan(source.copy(hasAudio = false), 1_000_000))
    }

    @Test
    fun planVideoBitrateTooLowIsNull() {
        assertNull(VideoPlanner.plan(source, 100_000))
        assertNull(VideoPlanner.plan(source.copy(hasAudio = false), 100_000))
    }

    @Test
    fun planAudioTiers() {
        assertEquals(VideoPlanner.Plan(336000, 64000, 360, 30), VideoPlanner.plan(source, 543479))
        assertEquals(VideoPlanner.Plan(168000, 32000, 240, 15), VideoPlanner.plan(source, 271740))
        assertEquals(VideoPlanner.Plan(175999, 24000, 240, 15), VideoPlanner.plan(source, 271739))
    }

    @Test
    fun planVideoBitrateCapped() {
        assertEquals(VideoPlanner.Plan(2500000, 64000, 720, 30), VideoPlanner.plan(source, 100_000_000))
    }

    @Test
    fun planShortSide() {
        assertEquals(720, VideoPlanner.plan(source, 100_000_000)!!.shortSide)
        assertEquals(358, VideoPlanner.plan(source.copy(width = 359, height = 359), 100_000_000)!!.shortSide)
        assertEquals(2, VideoPlanner.plan(source.copy(width = 3, height = 3), 100_000_000)!!.shortSide)
        assertEquals(2, VideoPlanner.plan(source.copy(width = 1, height = 1), 100_000_000)!!.shortSide)
    }

    @Test
    fun planMaxFrameRate() {
        assertEquals(30, VideoPlanner.plan(source.copy(frameRate = 30f), 1_000_000)!!.maxFrameRate)
        assertEquals(16, VideoPlanner.plan(source.copy(frameRate = 15.5f), 1_000_000)!!.maxFrameRate)
        assertEquals(30, VideoPlanner.plan(source.copy(frameRate = 60f), 1_000_000)!!.maxFrameRate)
        assertEquals(30, VideoPlanner.plan(source.copy(frameRate = 0f), 1_000_000)!!.maxFrameRate)
        assertEquals(30, VideoPlanner.plan(source.copy(frameRate = -1f), 1_000_000)!!.maxFrameRate)
    }

    @Test
    fun nextTarget() {
        assertEquals(138240L, VideoPlanner.nextTarget(100000, 200000, 307200))
        assertEquals(27648000000L, VideoPlanner.nextTarget(100000, 0, 307200))
        assertEquals(0L, VideoPlanner.nextTarget(0, 1000, 307200))
        assertEquals(9000L, VideoPlanner.nextTarget(100000, 1000, 100))
    }

    @Test
    fun minBytes() {
        assertEquals(141305L, VideoPlanner.minBytes(10000, true))
        assertEquals(108696L, VideoPlanner.minBytes(10000, false))
        assertEquals(14131L, VideoPlanner.minBytes(500, true))
    }

    @Test
    fun maxSeconds() {
        assertEquals(92, VideoPlanner.maxSeconds(1_000_000, false))
        assertEquals(70, VideoPlanner.maxSeconds(1_000_000, true))
        assertEquals(0, VideoPlanner.maxSeconds(0, false))
        assertEquals(0, VideoPlanner.maxSeconds(-1000, true))
    }

    private val base = VideoPlanner.Plan(600_000, 0, 360, 30)

    @Test fun retryScalesBitrateAndKeepsTheResolution() {
        assertEquals(VideoPlanner.Plan(380_000, 0, 360, 30), VideoPlanner.retry(base, 1_500_000, 1_000_000, 20_000))
    }

    @Test fun retryDropsResolutionOnlyWhenTheBitrateIsTooLowForIt() {
        assertEquals(VideoPlanner.Plan(114_000, 0, 240, 15), VideoPlanner.retry(base, 5_000_000, 1_000_000, 20_000))
    }

    @Test fun retryDropsOneResolutionWhenTheEncoderIsStuck() {
        assertEquals(
            VideoPlanner.Plan(518_181, 0, 240, 15),
            VideoPlanner.retry(base, 1_100_000, 1_000_000, 20_000, stuck = true)
        )
    }

    @Test fun retryGoesUpAfterAnUndershoot() {
        assertEquals(VideoPlanner.Plan(1_140_000, 0, 360, 30), VideoPlanner.retry(base, 500_000, 1_000_000, 20_000))
    }

    @Test fun retryWithNothingLeftToChangeIsNull() {
        assertNull(VideoPlanner.retry(VideoPlanner.Plan(80_000, 0, 144, 15), 2_000_000, 100_000, 20_000))
    }
}
