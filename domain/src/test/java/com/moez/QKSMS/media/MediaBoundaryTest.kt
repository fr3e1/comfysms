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

import dev.octoshrimpy.quik.media.MediaBudget.Item
import dev.octoshrimpy.quik.media.MediaBudget.Kind
import dev.octoshrimpy.quik.media.MediaBudget.Result
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Realistic and extreme inputs for CONTRACT.md 15.2 to 15.4; expected values are computed by hand. */
class MediaBoundaryTest {

    // 300 KiB limit, one recipient, three parts.
    private val usable = MmsLimits.usableBytes(MmsLimits.limitBytes(300, 0), 1, 3, 0).toLong()

    private val uhd = VideoPlanner.Source(3840, 2160, 60_000, 60f, true)

    @Test
    fun usableAtTinyLimit() {
        assertEquals(288984L, usable)
    }

    @Test
    fun threePhotosShareTinyLimit() {
        val photo = Item(Kind.IMAGE, 3_000_000, ImageFit.MIN_IMAGE_BYTES)
        assertEquals(Result.Ok(listOf(96328L, 96328L, 96328L)), MediaBudget.split(usable, listOf(photo, photo, photo)))
    }

    @Test
    fun mixedAttachmentsSplitByWeight() {
        val items = listOf(
            Item(Kind.IMAGE, 3_000_000, ImageFit.MIN_IMAGE_BYTES),
            Item(Kind.GIF, 500_000, ImageFit.MIN_GIF_BYTES),
            Item(Kind.VIDEO, 50_000_000, VideoPlanner.minBytes(10_000, true)),
            Item(Kind.FIXED, 1_000, 0)
        )
        assertEquals(Result.Ok(listOf(32657L, 65314L, 190013L, 1000L)), MediaBudget.split(usable, items))
    }

    @Test
    fun tooManyPhotosForTinyLimit() {
        val items = List(15) { Item(Kind.IMAGE, 3_000_000, ImageFit.MIN_IMAGE_BYTES) }
        assertEquals(Result.TooLarge(307200), MediaBudget.split(usable, items))
    }

    @Test
    fun thirtySecondVideoDoesNotFitTinyLimit() {
        val video = Item(Kind.VIDEO, 60_000_000, VideoPlanner.minBytes(30_000, true))
        assertEquals(Result.TooLarge(423914), MediaBudget.split(usable, listOf(video)))
        assertEquals(20, VideoPlanner.maxSeconds(usable, true))
    }

    @Test
    fun photo4000x3000() {
        val first = ImageFit.first(4000, 3000)
        assertEquals(ImageFit.Step(2048, 90), first)
        assertEquals(ImageFit.first(4000, 3000), ImageFit.first(3000, 4000))
        assertEquals(ImageFit.Step(1024, 75), ImageFit.next(first, 900_000, 96328))
    }

    @Test
    fun imageLadderEnds() {
        val steps = generateSequence(ImageFit.first(4000, 3000)) { ImageFit.next(it, 10_000_000, 100_000) }
            .take(20).toList()
        assertEquals(
            listOf(
                ImageFit.Step(2048, 90), ImageFit.Step(1024, 75), ImageFit.Step(1024, 60), ImageFit.Step(1024, 50),
                ImageFit.Step(320, 50),
                ImageFit.Step(320, 40)
            ),
            steps
        )
    }

    @Test
    fun minuteOf4kAtHardCap() {
        assertEquals(
            VideoPlanner.Plan(579126, 64000, 360, 30),
            VideoPlanner.plan(uhd, MmsLimits.HARD_CAP_BYTES.toLong())
        )
        val portrait = uhd.copy(width = 2160, height = 3840)
        assertEquals(360, VideoPlanner.plan(portrait, MmsLimits.HARD_CAP_BYTES.toLong())!!.shortSide)
    }

    @Test
    fun longestVideoAtHardCap() {
        val cap = MmsLimits.HARD_CAP_BYTES.toLong()
        assertNull(VideoPlanner.plan(uhd.copy(durationMs = 600_000), cap))
        assertEquals(371, VideoPlanner.maxSeconds(cap, true))
        assertEquals(5242392L, VideoPlanner.minBytes(371_000, true))
    }

    @Test
    fun zeroOrUnknownDurationCountsAsOneSecond() {
        assertEquals(14131L, VideoPlanner.minBytes(0, true))
        assertEquals(14131L, VideoPlanner.minBytes(-1, true))
        assertEquals(VideoPlanner.plan(uhd.copy(durationMs = 1000), usable), VideoPlanner.plan(uhd.copy(durationMs = 0), usable))
    }

    @Test
    fun unknownDimensionsAndFrameRate() {
        // The contract floors the short side at 2; callers must not pass unknown dimensions as a real size.
        val unknown = VideoPlanner.Source(0, 0, 10_000, Float.NaN, true)
        assertEquals(VideoPlanner.Plan(180692, 32000, 2, 15), VideoPlanner.plan(unknown, usable))
    }

    @Test
    fun corruptHugeDurationNeverLooksSmall() {
        val needed = VideoPlanner.minBytes(Long.MAX_VALUE, true)
        assertEquals(true, needed > MmsLimits.HARD_CAP_BYTES)
        assertEquals(Result.TooLarge(needed), MediaBudget.split(usable, listOf(Item(Kind.VIDEO, 1, needed))))
        assertNull(VideoPlanner.plan(uhd.copy(durationMs = Long.MAX_VALUE), usable))
    }

    @Test
    fun hugeTargetDoesNotWrap() {
        assertEquals(2_500_000, VideoPlanner.plan(uhd, Long.MAX_VALUE)!!.videoBitrate)
        assertEquals(Int.MAX_VALUE, VideoPlanner.maxSeconds(Long.MAX_VALUE, false))
        assertEquals(0, VideoPlanner.maxSeconds(Long.MIN_VALUE, false))
    }

    @Test
    fun budgetSumSaturates() {
        val huge = Item(Kind.FIXED, Long.MAX_VALUE, 0)
        assertEquals(Result.TooLarge(Long.MAX_VALUE), MediaBudget.split(usable, listOf(huge, huge)))
    }

    @Test
    fun budgetShareDoesNotOverflow() {
        val items = listOf(Item(Kind.IMAGE, Long.MAX_VALUE, 0), Item(Kind.VIDEO, Long.MAX_VALUE, 0))
        assertEquals(
            Result.Ok(listOf(1844674407370955161L, 7378697629483820645L)),
            MediaBudget.split(Long.MAX_VALUE, items)
        )
    }

    @Test
    fun equalNamesStayDistinct() {
        val used = mutableSetOf<String>()
        val names = List(3) {
            MediaTypes.uniqueFileName("IMG.jpg", "image/jpeg", used).also { used.add(it.substringBeforeLast('.')) }
        }
        assertEquals(listOf("IMG.jpg", "IMG_2.jpg", "IMG_3.jpg"), names)
    }
}
