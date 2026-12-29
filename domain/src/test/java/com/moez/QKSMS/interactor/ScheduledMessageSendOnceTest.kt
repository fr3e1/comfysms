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
package dev.octoshrimpy.quik.interactor

import dev.octoshrimpy.quik.model.ScheduledMessage
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import io.realm.RealmResults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class ScheduledMessageSendOnceTest {

    /** In-memory repository honouring the claim contract: the first claim returns the row and removes it. */
    private class FakeRepo(vararg ids: Long) : ScheduledMessageRepository {
        val rows = ids.associateWith { ScheduledMessage(id = it) }.toMutableMap()
        override fun claimScheduledMessage(id: Long): ScheduledMessage? = synchronized(rows) { rows.remove(id) }
        override fun saveScheduledMessage(date: Long, subId: Int, recipients: List<String>, sendAsGroup: Boolean,
                                          body: String, attachments: List<String>, conversationId: Long) = TODO()
        override fun updateScheduledMessage(scheduledMessage: ScheduledMessage) = TODO()
        override fun getScheduledMessages(): RealmResults<ScheduledMessage> = TODO()
        override fun getScheduledMessage(id: Long): ScheduledMessage? = TODO()
        override fun getScheduledMessagesForConversation(conversationId: Long): RealmResults<ScheduledMessage> = TODO()
        override fun deleteScheduledMessage(id: Long) = TODO()
        override fun deleteScheduledMessages(ids: List<Long>) = TODO()
        override fun getAllScheduledMessageIdsSnapshot(): List<Long> = TODO()
    }

    @Test
    fun secondClaimOfTheSameMessageGetsNothing() {
        val repo = FakeRepo(7L)
        val sent = listOf(repo.claimScheduledMessage(7L), repo.claimScheduledMessage(7L)).filterNotNull()
        assertEquals(1, sent.size)
        assertNull(repo.claimScheduledMessage(7L))
    }

    @Test
    fun sendScheduledMessageClaimsInsteadOfPeeking() {
        // SendScheduledMessage must go through claimScheduledMessage (first stage of its chain); getScheduledMessage
        // would let alarm, boot and app-start senders each send the same row
        val source = java.io.File("src/main/java/com/moez/QKSMS/interactor/SendScheduledMessage.kt").readText()
        assertTrue(source.contains("state.begin("))
        val state = java.io.File("src/main/java/com/moez/QKSMS/util/ScheduledFiles.kt").readText()
        assertTrue(state.substringAfter("fun begin(").substringBefore("fun progress(")
            .contains("repo.claimScheduledMessage("))
        assertFalse(source.contains("::getScheduledMessage"))
        assertFalse(source.contains(".getScheduledMessage("))
    }

    @Test
    fun rearmOnlyArmsAndNeverSends() {
        val armed = mutableListOf<Pair<Long, Long>>()
        RearmScheduledMessageAlarms.rearm(listOf(1L to 100L, 2L to 50L)) { id, date -> armed += id to date }
        assertEquals(listOf(1L to 100L, 2L to 50L), armed)
        // no way to send from the re-arm interactor: it is not given SendScheduledMessage
        val deps = RearmScheduledMessageAlarms::class.java.constructors.single().parameterTypes.toList()
        assertFalse(deps.contains(SendScheduledMessage::class.java))
    }
}
