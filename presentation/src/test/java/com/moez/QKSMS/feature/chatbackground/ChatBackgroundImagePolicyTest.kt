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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatBackgroundImagePolicyTest {

    @Test fun acceptSize() {
        assertTrue(ChatBackgroundImagePolicy.acceptSize(null))
        assertFalse(ChatBackgroundImagePolicy.acceptSize(0L))
        assertFalse(ChatBackgroundImagePolicy.acceptSize(-5L))
        assertTrue(ChatBackgroundImagePolicy.acceptSize(1L))
        assertTrue(ChatBackgroundImagePolicy.acceptSize(ChatBackgroundImagePolicy.MAX_INPUT_BYTES))
        assertFalse(ChatBackgroundImagePolicy.acceptSize(ChatBackgroundImagePolicy.MAX_INPUT_BYTES + 1))
    }

    @Test fun acceptDimensions() {
        assertTrue(ChatBackgroundImagePolicy.acceptDimensions(1, 1))
        assertTrue(ChatBackgroundImagePolicy.acceptDimensions(16384, 100))
        assertTrue(ChatBackgroundImagePolicy.acceptDimensions(100, 16384))
        assertFalse(ChatBackgroundImagePolicy.acceptDimensions(16385, 100))
        assertFalse(ChatBackgroundImagePolicy.acceptDimensions(100, 16385))
        assertFalse(ChatBackgroundImagePolicy.acceptDimensions(0, 100))
        assertFalse(ChatBackgroundImagePolicy.acceptDimensions(100, 0))
        assertFalse(ChatBackgroundImagePolicy.acceptDimensions(-1, 100))
    }

    @Test fun inSampleSize() {
        assertEquals(1, ChatBackgroundImagePolicy.inSampleSize(100, 100))
        assertEquals(1, ChatBackgroundImagePolicy.inSampleSize(2048, 10))
        assertEquals(1, ChatBackgroundImagePolicy.inSampleSize(4095, 3900))    // 15.97 MP, under the pixel cap
        assertEquals(2, ChatBackgroundImagePolicy.inSampleSize(4095, 4095))    // 16.8 MP: pixel cap
        assertEquals(2, ChatBackgroundImagePolicy.inSampleSize(4096, 100))
        assertEquals(2, ChatBackgroundImagePolicy.inSampleSize(100, 8191))
        assertEquals(4, ChatBackgroundImagePolicy.inSampleSize(8192, 8192))
        assertEquals(8, ChatBackgroundImagePolicy.inSampleSize(16384, 1))
        assertEquals(8, ChatBackgroundImagePolicy.inSampleSize(16384, 16384))
        assertEquals(2, ChatBackgroundImagePolicy.inSampleSize(4096, 4096))
        for ((w, h) in listOf(4095 to 4095, 4096 to 4096, 16384 to 16384, 16384 to 100, 9000 to 7000)) {
            val s = ChatBackgroundImagePolicy.inSampleSize(w, h)
            assertTrue(maxOf(w, h) / s < 2 * ChatBackgroundImagePolicy.MAX_EDGE_PX)
            assertTrue((w / s).toLong() * (h / s) <= ChatBackgroundImagePolicy.MAX_DECODE_PIXELS)
        }
    }

    @Test fun targetSize_does_not_upscale() {
        assertEquals(Pair(100, 50), ChatBackgroundImagePolicy.targetSize(100, 50))
        assertEquals(Pair(2048, 1024), ChatBackgroundImagePolicy.targetSize(2048, 1024))
    }

    @Test fun targetSize_scales_longest_edge_to_max() {
        assertEquals(Pair(2048, 1024), ChatBackgroundImagePolicy.targetSize(4096, 2048))
        assertEquals(Pair(1024, 2048), ChatBackgroundImagePolicy.targetSize(3000, 6000))
        assertEquals(Pair(2048, 1536), ChatBackgroundImagePolicy.targetSize(4000, 3000))
    }

    @Test fun targetSize_rounds_and_never_collapses_to_zero() {
        assertEquals(Pair(2048, 1), ChatBackgroundImagePolicy.targetSize(16384, 1))
        assertEquals(Pair(1, 2048), ChatBackgroundImagePolicy.targetSize(1, 16384))
        // 3001 * (2048/4001) = 1536.0... rounds to nearest
        assertEquals(Pair(2048, 1536), ChatBackgroundImagePolicy.targetSize(4001, 3001))
    }

}
