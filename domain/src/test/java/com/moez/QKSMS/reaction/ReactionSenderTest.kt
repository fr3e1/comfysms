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
package dev.octoshrimpy.quik.reaction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReactionSenderTest {
    @Test fun of() {
        assertEquals("@self", ReactionSender.of(true, "+15551234"))
        assertEquals("+15551234", ReactionSender.of(false, "+15551234"))
    }

    @Test fun incomingAddressCannotPoseAsSelf() {
        assertEquals("#@self", ReactionSender.of(false, "@self"))
        assertEquals("#@self~7", ReactionSender.of(false, "@self~7"))
        assertTrue(ReactionSender.isDisplayed(ReactionSender.of(false, "@self~7")))
        assertEquals(null, ReactionSender.shadowOwner(ReactionSender.of(false, "@self~7")))
        assertEquals("@self", ReactionSender.of(true, "@self~7"))
    }

    @Test fun shadowRoundTrip() {
        val s = ReactionSender.shadowOf(42)
        assertEquals("@self~42", s)
        assertTrue(ReactionSender.isShadow(s))
        assertEquals(42L, ReactionSender.shadowOwner(s))
        assertFalse(ReactionSender.isDisplayed(s))
    }

    @Test fun selfIsNotShadow() {
        assertFalse(ReactionSender.isShadow("@self"))
        assertNull(ReactionSender.shadowOwner("@self"))
        assertTrue(ReactionSender.isDisplayed("@self"))
        assertTrue(ReactionSender.isDisplayed("+15551234"))
    }
}
