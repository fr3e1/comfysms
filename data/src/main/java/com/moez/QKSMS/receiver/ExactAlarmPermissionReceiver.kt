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
package dev.octoshrimpy.quik.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.android.AndroidInjection
import dev.octoshrimpy.quik.interactor.RearmScheduledMessageAlarms
import javax.inject.Inject

/**
 * Receives the system broadcast sent when the user grants or revokes the exact alarm permission,
 * and re-arms all pending scheduled-message alarms (re-arm only: sending overdue messages is the boot path).
 */
class ExactAlarmPermissionReceiver : BroadcastReceiver() {

    @Inject lateinit var rearmScheduledMessageAlarms: RearmScheduledMessageAlarms

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED") return
        AndroidInjection.inject(this, context)

        val result = goAsync()
        rearmScheduledMessageAlarms.execute(Unit) { result.finish() }
    }

}
