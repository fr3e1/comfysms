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

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The GIF encoder needs Android bitmaps, so its two rules are guarded in the source. */
class GifEncodingGuardTest {

    private fun source(name: String): String {
        val relative = "src/main/java/com/moez/QKSMS/util/$name"
        return listOf(File(relative), File("data/$relative")).first { it.isFile }.readText()
    }

    @Test fun scaledGifsKeepTheirLoopCount() {
        assertTrue(source("GifEncoder.kt").contains("encoder.setRepeat(decoder.netscapeLoopCount)"))
    }

    @Test fun frameDelayIsSetBeforeItsFrame() {
        val encoder = source("GifEncoder.kt")
        assertTrue(encoder.indexOf("encoder.setDelay(") in 0 until encoder.indexOf("encoder.addFrame("))
    }

    @Test fun frameLoopStopsAndTargetIsReleased() {
        assertTrue(source("GifEncoder.kt").contains("if (shouldStop()) return false"))
        assertTrue(source("ImageUtils.kt").contains("glide.clear(target)"))
    }
}
