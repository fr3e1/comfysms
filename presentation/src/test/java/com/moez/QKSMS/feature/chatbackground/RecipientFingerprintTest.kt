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

import dev.octoshrimpy.quik.feature.chatbackground.RecipientFingerprint.Decision
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RecipientFingerprintTest {

    @Test fun sameRecipientsMatchRegardlessOfOrderFormatAndDuplicates() {
        val a = RecipientFingerprint.of(listOf("+1 (555) 010-1234", "Bob@Example.com"))
        val b = RecipientFingerprint.of(listOf("bob@example.com ", "5550101234", "5550101234"))
        assertNotNull(a)
        assertEquals(a, b)
        assertEquals(KEEP_FOR_SAME, RecipientFingerprint.decide(a!!, b))
    }

    @Test fun differentRecipientsMismatch() {
        val a = RecipientFingerprint.of(listOf("5550101234"))!!
        val b = RecipientFingerprint.of(listOf("5550109999"))!!
        assertNotEquals(a, b)
        assertEquals(Decision.MISMATCH, RecipientFingerprint.decide(a, b))
        assertNotEquals(a, RecipientFingerprint.of(listOf("5550101234", "5550109999")))
    }

    @Test fun legacyThreadWithoutAFingerprintAdoptsTheCurrentOne() {
        val current = RecipientFingerprint.of(listOf("5550101234"))
        assertEquals(Decision.ADOPT, RecipientFingerprint.decide("", current))
    }

    @Test fun unknownRecipientsKeepWhateverIsStored() {
        assertEquals(Decision.KEEP, RecipientFingerprint.decide("abc", null))
        assertEquals(Decision.KEEP, RecipientFingerprint.decide("", null))
    }

    @Test fun noUsableAddressGivesNull() {
        assertNull(RecipientFingerprint.of(emptyList()))
        assertNull(RecipientFingerprint.of(listOf("", "  ", "---")))
    }

    @Test fun theHashNeverContainsTheRawAddress() {
        val number = "5550101234"
        val email = "bob@example.com"
        val hash = RecipientFingerprint.of(listOf("+1 $number", email))!!
        assertEquals(64, hash.length)
        assertFalse(hash.contains(number))
        assertFalse(hash.contains("bob"))
        assertFalse(hash.contains("@"))
        assertEquals(true, hash.all { it in '0'..'9' || it in 'a'..'f' })
    }

    private companion object {
        val KEEP_FOR_SAME = Decision.KEEP
    }
}
