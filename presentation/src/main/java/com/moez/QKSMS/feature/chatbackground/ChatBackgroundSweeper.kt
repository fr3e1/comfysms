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
package dev.octoshrimpy.quik.feature.chatbackground

import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.SyncRepository
import io.reactivex.disposables.Disposable
import io.reactivex.schedulers.Schedulers
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/** Pure rule for when a sweep may run (ADR-041). */
object ChatBackgroundSweepTrigger {

    /**
     * A sync that was in progress has just finished. The sync reports Running, then ParsingEmojis, then Idle, so both
     * in-progress states count as "was syncing". Idle -> Idle and the initial Idle never trigger.
     */
    fun isCompletion(previous: SyncRepository.SyncProgress, current: SyncRepository.SyncProgress): Boolean =
        current is SyncRepository.SyncProgress.Idle && previous !is SyncRepository.SyncProgress.Idle
}

/**
 * Secondary cleanup (ADR-041): after a completed sync, deletes the images of threads that are in neither Realm nor
 * the telephony provider. Never sweeps on startup without a completed sync.
 */
@Singleton
class ChatBackgroundSweeper @Inject constructor(
    private val syncRepo: SyncRepository,
    private val conversationRepo: ConversationRepository,
    private val store: ChatBackgroundStore
) {

    private var subscription: Disposable? = null

    @Synchronized
    fun start() {
        if (subscription != null) return
        subscription = syncRepo.syncProgress
            .buffer(2, 1)
            .filter { it.size == 2 && ChatBackgroundSweepTrigger.isCompletion(it[0], it[1]) }
            .observeOn(Schedulers.io())
            .subscribe({ sweep() }, { Timber.w(it, "chat background sweeper stopped") })
    }

    private fun sweep() {
        try {
            val started = System.currentTimeMillis()
            store.sweep(conversationRepo.getAllThreadIds(), conversationRepo.getTelephonyThreadIds(), started)
        } catch (e: Exception) {
            Timber.w(e, "chat background sweep failed")
        }
    }
}
