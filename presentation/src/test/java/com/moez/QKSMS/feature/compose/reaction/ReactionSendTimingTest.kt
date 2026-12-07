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

import dev.octoshrimpy.quik.manager.AlarmPolicy
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Test

class ReactionSendTimingTest {

    @Test fun configuredDelayFollowsThePreference() {
        assertEquals(3000, ReactionSendTiming.configuredDelayMs(Preferences.SEND_DELAY_SHORT))
        assertEquals(5000, ReactionSendTiming.configuredDelayMs(Preferences.SEND_DELAY_MEDIUM))
        assertEquals(10000, ReactionSendTiming.configuredDelayMs(Preferences.SEND_DELAY_LONG))
        assertEquals(0, ReactionSendTiming.configuredDelayMs(Preferences.SEND_DELAY_NONE))
        assertEquals(0, ReactionSendTiming.configuredDelayMs(12345))
    }

    @Test fun exactAlarmsKeepTheConfiguredDelay() {
        assertEquals(5000, ReactionSendTiming.delayMs(Preferences.SEND_DELAY_MEDIUM, AlarmPolicy.Mode.EXACT))
        assertEquals(0, ReactionSendTiming.delayMs(Preferences.SEND_DELAY_NONE, AlarmPolicy.Mode.EXACT))
    }

    @Test fun inexactAlarmsSendNow() {
        assertEquals(0, ReactionSendTiming.delayMs(Preferences.SEND_DELAY_LONG, AlarmPolicy.Mode.INEXACT))
    }

}
