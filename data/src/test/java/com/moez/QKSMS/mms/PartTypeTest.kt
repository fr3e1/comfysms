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
package dev.octoshrimpy.quik.mms

import org.junit.Assert.assertEquals
import org.junit.Test

class PartTypeTest {
    private val jpeg = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())
    private val noHeader = { error("the header must not be read") }

    @Test fun specificTypeIsKeptWithoutReading() =
        assertEquals("image/jpeg", PartType.of("image/jpg", "a.bin", noHeader))

    @Test fun textAndSmilAreUntouched() {
        assertEquals("text/plain; charset=utf-8", PartType.of("text/plain; charset=utf-8", null, noHeader))
        assertEquals("application/smil", PartType.of("application/smil", "smil.xml", noHeader))
    }

    @Test fun genericTypeUsesTheFileName() =
        assertEquals("video/mp4", PartType.of("application/octet-stream", "clip.mp4", noHeader))

    @Test fun genericTypeWithoutExtensionIsSniffed() =
        assertEquals("image/jpeg", PartType.of("application/octet-stream", "part1") { jpeg })

    @Test fun declaredTypeStaysWhenNothingIsKnown() {
        assertEquals("application/octet-stream", PartType.of("application/octet-stream", null) { null })
        assertEquals("*/*", PartType.of(null, null) { byteArrayOf(1) })
    }
}
