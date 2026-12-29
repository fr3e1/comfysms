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
package dev.octoshrimpy.quik.media

import android.content.Context
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Observable
import timber.log.Timber
import javax.inject.Inject

/** Passes attachments through unchanged; no size fitting yet. */
class MediaPreparerImpl @Inject constructor(
    private val context: Context,
    prefs: Preferences
) : MediaPreparer {

    override fun prepare(request: MediaPrepareRequest): Observable<MediaPrepareEvent> =
        Observable.fromCallable<MediaPrepareEvent> {
            val items = request.attachments.map {
                PreparedMedia(it.uri, it.getType(context), it.getName(context), it.getSize(context))
            }
            MediaPrepareEvent.Ready(items, gifBecameStill = false)
        }.onErrorReturn {
            Timber.w("attachment unreadable")
            MediaPrepareEvent.Failed(MediaProblem.Unreadable)
        }
}
