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

import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.model.Message
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** A stored MMS may have no parts at all; what lists, notifications and sync ask of it must still work. */
class EmptyMmsTest {
    private fun stored(subject: String) = Message().also {
        it.type = Message.TYPE_MMS
        it.messageType = PushLookup.TYPE_RETRIEVE_CONF
        it.subject = subject
    }

    @Test fun subjectOnlyMessageShowsItsSubject() {
        val message = stored("Lunch?")
        assertEquals("Lunch?", message.getSummary())
        assertEquals("Lunch?", message.getText().trim())
        assertEquals(MmsDownloadPolicy.State.NONE, message.mediaDownloadState())
    }

    @Test fun messageWithNothingIsAnEmptyMessage() {
        val message = stored("")
        assertEquals("", message.getSummary())
        assertEquals("", message.getText())
        assertEquals("", message.getText(false))
        assertFalse(message.hasNonWhitespaceText())
    }
}
