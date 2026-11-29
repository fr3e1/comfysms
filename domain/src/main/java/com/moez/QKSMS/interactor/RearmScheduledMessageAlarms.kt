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

import dev.octoshrimpy.quik.manager.AlarmManager
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import io.reactivex.Flowable
import javax.inject.Inject

/**
 * Re-arms the alarm of every scheduled message and never sends anything. Used wherever the alarms may have been
 * dropped (app start, exact-alarm permission change). Overdue messages are sent by their alarm, or on boot by
 * [UpdateScheduledMessageAlarms]; sending from here too would duplicate them.
 */
class RearmScheduledMessageAlarms @Inject constructor(
    private val alarmManager: AlarmManager,
    private val scheduledMessageRepo: ScheduledMessageRepository
) : Interactor<Unit>() {

    companion object {
        /** Calls [arm] once per (id, date) entry. */
        fun rearm(entries: List<Pair<Long, Long>>, arm: (id: Long, date: Long) -> Unit) =
            entries.forEach { (id, date) -> arm(id, date) }
    }

    override fun buildObservable(params: Unit): Flowable<*> =
        Flowable.just(params)
            .map { scheduledMessageRepo.getScheduledMessages().map { Pair(it.id, it.date) } }
            .doOnNext { entries ->
                rearm(entries) { id, date ->
                    alarmManager.setAlarm(date, alarmManager.getScheduledMessageIntent(id))
                }
            }
}
