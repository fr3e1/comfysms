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
package dev.octoshrimpy.quik.feature.compose.media

import dev.octoshrimpy.quik.media.MediaException
import dev.octoshrimpy.quik.media.MediaPrepareEvent
import dev.octoshrimpy.quik.media.MediaProblem
import io.reactivex.subjects.PublishSubject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OutgoingSendTest {

    private var progress: MediaPrepareEvent.Progress? = null
    private val send = OutgoingSend { value, _ -> progress = value }
    private val events = PublishSubject.create<MediaPrepareEvent>()
    private val problems = ArrayList<MediaProblem>()
    private var stores = 0
    private var sent = 0
    private var gifs = 0
    private var succeed: () -> Unit = {}
    private var fail: (Throwable) -> Unit = {}

    private fun start(media: Boolean = true) = send.start(
        if (media) events else null,
        1,
        { _, onSuccess, onError ->
            stores++
            succeed = onSuccess
            fail = onError
        },
        { gifs++ },
        { sent++ },
        { problems.add(it) }
    )

    @Test fun textIsStoredAtOnceAndLockedUntilTheCallback() {
        assertTrue(start(media = false))
        assertTrue(send.locked)
        assertFalse(send.cancel())
        succeed()
        assertFalse(send.locked)
        assertEquals(1, sent)
    }

    @Test fun aSecondSendIsRefusedWhilePreparingAndWhileStoring() {
        start()
        assertFalse(start())
        events.onNext(MediaPrepareEvent.Ready(emptyList(), false))
        assertFalse(start())
        assertEquals(1, stores)
    }

    @Test fun readyStoresOnceAndCannotBeCancelledAfterwards() {
        start()
        events.onNext(MediaPrepareEvent.Progress(0, 1, true, 40))
        assertEquals(40, progress?.percent)
        events.onNext(MediaPrepareEvent.Ready(emptyList(), true))
        events.onNext(MediaPrepareEvent.Ready(emptyList(), true))
        assertTrue(send.storing)
        assertFalse(send.cancel())
        assertEquals(1, stores)
        assertEquals(1, gifs)
        succeed()
        assertEquals(null, progress)
        assertEquals(1, sent)
    }

    @Test fun cancelStopsPreparingAndNothingIsStored() {
        start()
        assertTrue(send.cancel())
        assertFalse(events.hasObservers())
        assertFalse(send.locked)
        assertEquals(null, progress)
        assertEquals(0, stores)
        assertEquals(emptyList<MediaProblem>(), problems)
    }

    @Test fun failedPreparationReportsTheProblemAndUnlocks() {
        start()
        events.onNext(MediaPrepareEvent.Failed(MediaProblem.NoSpace))
        assertEquals(listOf<MediaProblem>(MediaProblem.NoSpace), problems)
        assertFalse(send.locked)
        assertEquals(0, stores)
    }

    @Test fun errorOrSilentEndOfPreparationIsNotCreated() {
        start()
        events.onError(IllegalStateException())
        assertFalse(send.locked)
        send.start(PublishSubject.create<MediaPrepareEvent>().also { it.onComplete() }, 1,
            { _, _, _ -> }, {}, {}, { problems.add(it) })
        assertEquals(listOf<MediaProblem>(MediaProblem.NotCreated, MediaProblem.NotCreated), problems)
        assertFalse(send.locked)
    }

    @Test fun storeErrorKeepsTheProblemOfAMediaException() {
        start(media = false)
        fail(MediaException(MediaProblem.Unreadable))
        start(media = false)
        fail(RuntimeException())
        assertEquals(listOf(MediaProblem.Unreadable, MediaProblem.NotCreated), problems)
        assertEquals(0, sent)
        assertFalse(send.locked)
    }

    @Test fun storeThatThrowsIsReported() {
        send.start(null, 0, { _, _, _ -> throw SecurityException() }, {}, {}, { problems.add(it) })
        assertEquals(listOf<MediaProblem>(MediaProblem.NotCreated), problems)
        assertFalse(send.locked)
    }

}
