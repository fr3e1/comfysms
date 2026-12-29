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

import io.reactivex.Flowable
import org.junit.Assert.assertEquals
import org.junit.Test

class ScheduledSendTest {

    @Test fun oneFailureDoesNotStopTheOtherRecipients() {
        val sent = mutableListOf<String>()
        val failed = SendScheduledMessage.sendEach(listOf(listOf("a"), listOf("b"), listOf("c")), { target ->
            if (target == listOf("b")) throw IllegalStateException()
            sent += target
            Flowable.just(Unit)
        }).blockingGet()

        assertEquals(listOf("a", "c"), sent)
        assertEquals(listOf("b"), failed)
    }

    @Test fun eachStoredRecipientIsRecordedBeforeTheNextSend() {
        val events = mutableListOf<String>()
        SendScheduledMessage.sendEach(listOf(listOf("a"), listOf("b")), { target ->
            events += "send $target"
            Flowable.just(Unit)
        }, { events += "stored $it" }).blockingGet()

        assertEquals(listOf("send [a]", "stored [a]", "send [b]", "stored [b]"), events)
    }

    @Test fun aFailedGroupSendKeepsEveryRecipient() {
        val failed = SendScheduledMessage.sendEach(listOf(listOf("a", "b")), {
            Flowable.error<Unit>(IllegalStateException())
        }).blockingGet()

        assertEquals(listOf("a", "b"), failed)
    }

    @Test fun allAlarmsAreArmedBeforeTheFirstSendAndNoRowStopsAnother() {
        val events = mutableListOf<String>()
        UpdateScheduledMessageAlarms.armThenSend(
            listOf(1L to 10L, 2L to 20L, 3L to 500L), 100L,
            { id, _ ->
                if (id == 1L) throw SecurityException()
                events += "arm $id"
            },
            { id ->
                events += "send $id"
                if (id == 1L) Flowable.error<Unit>(IllegalStateException()) else Flowable.just(Unit)
            }
        ).blockingSubscribe()

        assertEquals(listOf("arm 2", "arm 3", "send 1", "send 2"), events)
    }
}
