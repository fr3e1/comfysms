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
import dev.octoshrimpy.quik.media.PreparedMedia
import io.reactivex.Observable
import io.reactivex.observers.DisposableObserver

/**
 * The one message the composer is sending: prepare its media (can be cancelled), then store it (cannot).
 * Main thread only. Every [start] ends in exactly one of onSent, onProblem or a successful [cancel].
 */
class OutgoingSend(private val onChange: (MediaPrepareEvent.Progress?, storing: Boolean) -> Unit) {

    private var preparation: DisposableObserver<MediaPrepareEvent>? = null
    private var progress: MediaPrepareEvent.Progress? = null

    var storing = false
        private set

    /** While true nothing may change the message in the composer. */
    val locked: Boolean get() = storing || preparation != null

    /**
     * [events] is null for a message without attachments, else it must deliver on the main thread.
     * [store] gets the prepared media and must call exactly one of its two callbacks.
     * Returns false, doing nothing, while another send is running.
     */
    fun start(
        events: Observable<MediaPrepareEvent>?,
        attachmentCount: Int,
        store: (List<PreparedMedia>, onSuccess: () -> Unit, onError: (Throwable) -> Unit) -> Unit,
        onGifBecameStill: () -> Unit,
        onSent: () -> Unit,
        onProblem: (MediaProblem) -> Unit
    ): Boolean {
        if (locked) return false

        if (events == null) {
            store(emptyList(), store, onSent, onProblem)
            return true
        }

        val observer = object : DisposableObserver<MediaPrepareEvent>() {
            override fun onNext(event: MediaPrepareEvent) {
                when (event) {
                    is MediaPrepareEvent.Progress -> publish(event)
                    is MediaPrepareEvent.Ready -> {
                        finishPreparing()
                        if (event.gifBecameStill) onGifBecameStill()
                        store(event.items, store, onSent, onProblem)
                    }
                    is MediaPrepareEvent.Failed -> fail(event.problem)
                }
            }

            override fun onError(e: Throwable) = fail(problemOf(e))

            // an end without Ready or Failed must not leave the composer locked
            override fun onComplete() = fail(MediaProblem.NotCreated)

            private fun fail(problem: MediaProblem) {
                finishPreparing()
                publish(null)
                onProblem(problem)
            }
        }
        preparation = observer
        publish(MediaPrepareEvent.Progress(0, attachmentCount, false, 0))
        events.subscribe(observer)
        return true
    }

    /** Stops preparing. False when there is nothing that can be cancelled. */
    fun cancel(): Boolean {
        if (preparation == null) return false
        finishPreparing()
        publish(null)
        return true
    }

    private fun finishPreparing() {
        val finished = preparation
        preparation = null
        finished?.dispose()
    }

    private fun store(
        items: List<PreparedMedia>,
        call: (List<PreparedMedia>, () -> Unit, (Throwable) -> Unit) -> Unit,
        onSent: () -> Unit,
        onProblem: (MediaProblem) -> Unit
    ) {
        storing = true
        publish(progress)
        val failed = { error: Throwable ->
            storing = false
            publish(null)
            onProblem(problemOf(error))
        }
        try {
            call(items, {
                storing = false
                publish(null)
                onSent()
            }, failed)
        } catch (e: Exception) {
            failed(e)
        }
    }

    private fun publish(value: MediaPrepareEvent.Progress?) {
        progress = value
        onChange(value, storing)
    }

    private fun problemOf(error: Throwable): MediaProblem =
        (error as? MediaException)?.problem ?: MediaProblem.NotCreated

}
