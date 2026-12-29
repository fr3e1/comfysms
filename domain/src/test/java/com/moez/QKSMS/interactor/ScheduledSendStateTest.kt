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
package dev.octoshrimpy.quik.interactor

import dev.octoshrimpy.quik.model.ScheduledMessage
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import dev.octoshrimpy.quik.util.ScheduledSendState
import dev.octoshrimpy.quik.util.ScheduledSendState.Held
import io.realm.RealmList
import io.realm.RealmResults
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ScheduledSendStateTest {

    private class Repo : ScheduledMessageRepository {
        val rows = mutableMapOf<Long, ScheduledMessage>()
        override fun claimScheduledMessage(id: Long) = rows.remove(id)
        override fun updateScheduledMessage(scheduledMessage: ScheduledMessage) {
            rows[scheduledMessage.id] = scheduledMessage
        }
        override fun saveScheduledMessage(date: Long, subId: Int, recipients: List<String>, sendAsGroup: Boolean,
                                          body: String, attachments: List<String>, conversationId: Long) = TODO()
        override fun getScheduledMessages(): RealmResults<ScheduledMessage> = TODO()
        override fun getScheduledMessage(id: Long): ScheduledMessage? = TODO()
        override fun getScheduledMessagesForConversation(conversationId: Long): RealmResults<ScheduledMessage> = TODO()
        override fun deleteScheduledMessage(id: Long) = TODO()
        override fun deleteScheduledMessages(ids: List<Long>) = TODO()
        override fun getAllScheduledMessageIdsSnapshot(): List<Long> = TODO()
    }

    @get:Rule val folder = TemporaryFolder()
    private val repo = Repo()

    private fun process() = ScheduledSendState(repo, folder.root, mutableSetOf())

    private fun schedule(body: String = "hi") {
        repo.rows[1] = ScheduledMessage(id = 1, date = 5, body = body, recipients = RealmList("a", "b", "c"))
    }

    private fun recipients() = repo.rows[1]?.recipients?.toList()

    @Test fun processDeathMidSendKeepsTheUnsentRecipientsAndNeverResends() {
        schedule()
        val first = process()
        val message = first.begin(1)!!
        assertNotNull(repo.rows[1])
        assertNull(first.begin(1))
        assertEquals(Held.YES, first.holdBack(1))
        first.progress(message, listOf("b", "c"))

        val afterDeath = process()
        assertEquals(listOf("b", "c"), recipients())
        assertEquals(Held.INTERRUPTED, afterDeath.holdBack(1))
        assertEquals(Held.YES, afterDeath.holdBack(1))
        assertNotNull(afterDeath.begin(1)) // "send now" still works
    }

    @Test fun aFailedSendStaysHeld() {
        schedule()
        val state = process()
        assertTrue(state.finish(state.begin(1)!!, listOf("b")))
        assertEquals(listOf("b"), recipients())
        assertEquals(Held.YES, process().holdBack(1))
    }

    @Test fun successRemovesRowAndMarker() {
        schedule()
        val state = process()
        assertFalse(state.finish(state.begin(1)!!, emptyList()))
        assertNull(repo.rows[1])
        assertEquals(Held.NO, state.holdBack(1))
        assertEquals(0, folder.root.list()!!.size)
    }

    @Test fun aMessageBeingSentCannotBeEdited() {
        schedule()
        val state = process()
        val message = state.begin(1)!!

        assertFalse(state.edit(1) { throw AssertionError("opened while sending") })
        assertEquals("hi", repo.rows[1]?.body)

        state.finish(message, listOf("b"))
        val opened = mutableListOf<List<String>>()
        assertTrue(state.edit(1) { opened += it.recipients.toList() })
        assertEquals(listOf(listOf("b")), opened)
        assertNull(repo.rows[1])
    }

    @Test fun theRowIsKeptWhenTheEditorCannotOpen() {
        schedule()
        assertTrue(process().edit(1) { throw IllegalStateException() })
        assertEquals("hi", repo.rows[1]?.body)
    }

    @Test fun aRowDeletedOrReplacedMeanwhileIsLeftAlone() {
        schedule()
        val state = process()
        val message = state.begin(1)!!
        repo.rows.clear()
        assertFalse(state.finish(message, listOf("a")))
        assertNull(repo.rows[1])

        schedule()
        val old = state.begin(1)!!
        schedule("newer")
        assertFalse(state.finish(old, emptyList()))
        assertEquals("newer", repo.rows[1]?.body)
    }
}
