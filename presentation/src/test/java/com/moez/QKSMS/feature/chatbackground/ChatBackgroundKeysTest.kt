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
import java.io.File

class ChatBackgroundKeysTest {

    @Test fun twelveGlobalAndTwelvePerThreadKeys() {
        assertEquals(12, ChatBackgroundKeys.globalKeys().size)
        assertEquals(12, ChatBackgroundKeys.globalKeys().toSet().size)
        assertEquals(13, ChatBackgroundKeys.perThreadKeys(7).size)
        assertEquals(ChatBackgroundKeys.globalKeys().map { "${it}_7" } + "chatBackgroundFingerprint_7",
            ChatBackgroundKeys.perThreadKeys(7))
        assertFalse(ChatBackgroundKeys.globalKeys().any { it.contains("Fingerprint") })
        assertEquals("chatBackground", ChatBackgroundKeys.globalKeys().first())
        assertEquals("chatBackgroundMatchColors", ChatBackgroundKeys.globalKeys().last())
    }

    @Test fun noPerThreadKeysForGlobalOrNegativeIds() {
        assertTrue(ChatBackgroundKeys.perThreadKeys(0).isEmpty())
        assertTrue(ChatBackgroundKeys.perThreadKeys(-4).isEmpty())
    }

    @Test fun relevanceIsExactNotPrefix() {
        assertFalse(ChatBackgroundKeys.isRelevant("chatBackground_12", 1))
        assertTrue(ChatBackgroundKeys.isRelevant("chatBackground_1", 1))
        assertFalse(ChatBackgroundKeys.isRelevant("chatBackground_1", 12))
        assertTrue(ChatBackgroundKeys.isRelevant("chatBackgroundDim", 7))
        assertTrue(ChatBackgroundKeys.isRelevant("chatBackgroundDim_7", 7))
        assertFalse(ChatBackgroundKeys.isRelevant("chatBackgroundDim_8", 7))
        assertFalse(ChatBackgroundKeys.isRelevant("theme", 7))
        assertFalse(ChatBackgroundKeys.isRelevant("chatBackground_1", 0))
        assertFalse(ChatBackgroundKeys.isRelevant("chatBackground_1", -1))
        assertTrue(ChatBackgroundKeys.isRelevant("chatBackground", 0))
    }

    @Test fun noCollisionWithTheBaselineKeys() {
        val golden = File("../domain/src/test/resources/prefs-baseline-7f8b3371.txt")
        val baselineKeys = golden.readLines().filter { it.isNotEmpty() }.map { it.split("|")[1] }.toSet()
        assertTrue(baselineKeys.size > 40)
        val keys = ChatBackgroundKeys.globalKeys() + ChatBackgroundKeys.perThreadKeys(3) +
            ChatBackgroundKeys.perThreadKeys(123456)
        for (key in keys) assertFalse("$key collides", key in baselineKeys)
    }
}
