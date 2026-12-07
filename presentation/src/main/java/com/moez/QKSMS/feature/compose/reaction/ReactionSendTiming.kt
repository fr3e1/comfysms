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
package dev.octoshrimpy.quik.feature.compose.reaction

import dev.octoshrimpy.quik.feature.compose.SendTimingPolicy
import dev.octoshrimpy.quik.manager.AlarmPolicy
import dev.octoshrimpy.quik.util.Preferences

/** Undo delay of a reaction: the configured send delay, or none when exact alarms are denied (ADR-029). */
object ReactionSendTiming {

    fun configuredDelayMs(sendDelayPref: Int): Int = when (sendDelayPref) {
        Preferences.SEND_DELAY_SHORT -> 3000
        Preferences.SEND_DELAY_MEDIUM -> 5000
        Preferences.SEND_DELAY_LONG -> 10000
        else -> 0
    }

    fun delayMs(sendDelayPref: Int, alarmMode: AlarmPolicy.Mode): Int =
        if (SendTimingPolicy.undoDelay(alarmMode) == SendTimingPolicy.Action.SEND_NOW) 0
        else configuredDelayMs(sendDelayPref)

}
