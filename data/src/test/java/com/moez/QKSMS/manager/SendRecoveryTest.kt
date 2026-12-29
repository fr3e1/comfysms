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
package dev.octoshrimpy.quik.manager

import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import dev.octoshrimpy.quik.media.MmsSendError
import dev.octoshrimpy.quik.receiver.MessageSentReceiver
import dev.octoshrimpy.quik.receiver.mergedDraft
import dev.octoshrimpy.quik.worker.MmsSendWatchdogWorker
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SendRecoveryTest {

    @Test fun everyCopyIsWatchedBeforeTheFirstHandOverEvenIfItDies() {
        val events = mutableListOf<String>()
        runCatching {
            MmsSendWatchdogWorker.watchAllThenHandOver(
                listOf(1, 2, 3),
                watch = { events += "watch $it" },
                closeOriginal = { events += "close" },
                handOver = { throw IllegalStateException("process died") }
            )
        }
        assertEquals(listOf("watch 1", "watch 2", "watch 3", "close"), events)
    }

    @Test fun aMessageIsWatchedAsSoonAsItIsStored() {
        val source = File("src/main/java/com/moez/QKSMS/repository/MessageRepositoryImpl.kt").readText()
        val send = source.substringAfter("override fun sendNewMessages(").substringBefore("private fun queueDelayed(")
        assertTrue(send.indexOf("watch(message.id") in 0 until send.indexOf("return sendMessage(message)"))
    }

    @Test fun aReactionIsWatchedOnceStoredAndUnwatchedWhenDiscarded() {
        val source = File("src/main/java/com/moez/QKSMS/repository/MessageRepositoryImpl.kt").readText()
        val send = source.substringAfter("override fun sendReaction(").substringBefore("private fun applyReaction(")
        val stored = send.indexOf("stored = message")
        val watched = send.indexOf("watch(message.id")
        assertTrue(stored >= 0 && watched > stored && watched < send.indexOf("applyReaction("))
        val discard = source.substringAfter("private fun discardReaction(").substringBefore("override fun ")
        assertTrue(discard.contains("MmsSendWatchdogWorker.cancel("))
    }

    @Test fun aLaterPartDoesNotUndoARadioFailure() {
        assertFalse(MessageSentReceiver.mayMarkSent(inFailedBox = true, errorCode = 1))
        assertFalse(MessageSentReceiver.mayMarkSent(inFailedBox = true, errorCode = 0))
        assertTrue(MessageSentReceiver.mayMarkSent(inFailedBox = true, errorCode = MmsSendError.CODE_TIMEOUT))
        assertTrue(MessageSentReceiver.mayMarkSent(inFailedBox = false, errorCode = 1))
    }

    @Test fun aTimeoutDoesNotOverwriteASentMessage() {
        val timeout = MmsSendError.CODE_TIMEOUT
        assertFalse(MessageSentReceiver.mayMarkFailed(false, Mms.MESSAGE_BOX_SENT, timeout))
        assertFalse(MessageSentReceiver.mayMarkFailed(true, Sms.MESSAGE_TYPE_SENT, timeout))
        assertTrue(MessageSentReceiver.mayMarkFailed(false, Mms.MESSAGE_BOX_OUTBOX, timeout))
        assertTrue(MessageSentReceiver.mayMarkFailed(true, Sms.MESSAGE_TYPE_QUEUED, timeout))
        // a real radio result still applies after an earlier part succeeded
        assertTrue(MessageSentReceiver.mayMarkFailed(true, Sms.MESSAGE_TYPE_SENT, 1))
        assertFalse(MessageSentReceiver.mayMarkFailed(true, Sms.MESSAGE_TYPE_FAILED, 1))
    }

    @Test fun anUnsentReplyIsAddedToTheDraft() {
        assertEquals("reply", mergedDraft(null, "reply"))
        assertEquals("reply", mergedDraft("", "reply"))
        assertEquals("abc\nreply", mergedDraft("abc", "reply"))
    }
}
