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
package dev.octoshrimpy.quik.model

import dev.octoshrimpy.quik.media.MmsDownloadPolicy.State
import org.junit.Assert.assertEquals
import org.junit.Test

class MessageMediaStateTest {

    private fun message(type: String, messageType: Int, mmsStatus: Int) = Message().also {
        it.type = type
        it.messageType = messageType
        it.mmsStatus = mmsStatus
        it.body = "hello"
        it.subject = "Holiday"
    }

    private fun notification(mmsStatus: Int) = message(Message.TYPE_MMS, 130, mmsStatus)

    @Test
    fun smsIsNeverAMediaDownload() {
        val sms = message(Message.TYPE_SMS, 130, 0x81)
        assertEquals(State.NONE, sms.mediaDownloadState())
        assertEquals("hello", sms.getSummary())
    }

    @Test
    fun retrievedMmsKeepsItsOwnSummary() {
        val mms = message(Message.TYPE_MMS, 132, 0x82)
        assertEquals(State.NONE, mms.mediaDownloadState())
        assertEquals("Holiday", mms.getSummary())
    }

    @Test
    fun downloadingNotification() {
        assertEquals(State.DOWNLOADING, notification(0x81).mediaDownloadState())
        assertEquals("Media message", notification(0x81).getSummary())
    }

    @Test
    fun failedNotification() {
        assertEquals(State.FAILED, notification(0x82).mediaDownloadState())
        assertEquals("Media message: couldn't download", notification(0x82).getSummary())
    }

    @Test
    fun goneNotification() {
        assertEquals(State.GONE, notification(0x87).mediaDownloadState())
        assertEquals("Media message: no longer available", notification(0x87).getSummary())
    }
}
