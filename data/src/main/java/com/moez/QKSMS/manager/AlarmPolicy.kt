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
package dev.octoshrimpy.quik.manager

import android.app.AlarmManager
import android.app.PendingIntent
import android.os.Build

/** Chooses between exact and inexact alarms depending on the platform and the exact alarm permission state. */
object AlarmPolicy {

    enum class Mode { EXACT, INEXACT }

    /** Below API 31 exact alarms need no permission; from 31 they need SCHEDULE_EXACT_ALARM to be granted. */
    fun choose(sdkInt: Int, canScheduleExact: Boolean): Mode =
        if (sdkInt < 31 || canScheduleExact) Mode.EXACT else Mode.INEXACT

}

/** Schedules a wake-up alarm at [triggerAtMillis], exact when [AlarmPolicy] allows it, inexact otherwise. */
fun AlarmManager.setWakeupAlarmWithPolicy(triggerAtMillis: Long, operation: PendingIntent) {
    val canScheduleExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || canScheduleExactAlarms()
    when (AlarmPolicy.choose(Build.VERSION.SDK_INT, canScheduleExact)) {
        AlarmPolicy.Mode.EXACT -> setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        AlarmPolicy.Mode.INEXACT -> setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
    }
}
