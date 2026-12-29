/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.interactor

import dev.octoshrimpy.quik.util.tryOrNull
import dev.octoshrimpy.quik.manager.AlarmManager
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import io.reactivex.Flowable
import javax.inject.Inject

class UpdateScheduledMessageAlarms @Inject constructor(
    private val alarmManager: AlarmManager,
    private val scheduledMessageRepo: ScheduledMessageRepository,
    private val sendScheduledMessage: SendScheduledMessage
) : Interactor<Unit>() {

    companion object {
        /**
         * Arms the alarm of every (id, date) row, then sends the past-due ones one after the other.
         * One row's failure never stops another.
         */
        fun armThenSend(
            rows: List<Pair<Long, Long>>, now: Long, arm: (id: Long, date: Long) -> Unit, send: (Long) -> Flowable<*>
        ): Flowable<Any> {
            rows.forEach { (id, date) -> tryOrNull(true) { arm(id, date) } }

            return Flowable.fromIterable(rows.filter { (_, date) -> date < now })
                .concatMap { (id, _) ->
                    Flowable.defer { send(id) }
                        .cast(Any::class.java)
                        .onErrorResumeNext(Flowable.empty())
                }
        }
    }

    override fun buildObservable(params: Unit): Flowable<*> =
        Flowable.just(params)
            .map { scheduledMessageRepo.getScheduledMessages().map { Pair(it.id, it.date) } }
            .flatMap { rows ->
                armThenSend(
                    // failed or interrupted sends wait for the user
                    rows.filterNot { (id, _) -> sendScheduledMessage.holdBack(id) },
                    System.currentTimeMillis(),
                    { id, date -> alarmManager.setAlarm(date, alarmManager.getScheduledMessageIntent(id)) },
                    sendScheduledMessage::buildObservable
                )
            }

}
