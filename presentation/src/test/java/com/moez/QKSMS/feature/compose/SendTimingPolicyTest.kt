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
package dev.octoshrimpy.quik.feature.compose

import dev.octoshrimpy.quik.feature.compose.SendTimingPolicy.Action
import dev.octoshrimpy.quik.manager.AlarmPolicy
import org.junit.Assert.assertEquals
import org.junit.Test

class SendTimingPolicyTest {

    @Test fun scheduledExactSchedulesExactly() {
        assertEquals(Action.SCHEDULE_EXACT, SendTimingPolicy.scheduled(AlarmPolicy.Mode.EXACT))
    }

    @Test fun scheduledInexactPromptsThenSchedules() {
        assertEquals(Action.PROMPT_THEN_SCHEDULE_INEXACT, SendTimingPolicy.scheduled(AlarmPolicy.Mode.INEXACT))
    }

    @Test fun undoDelayExactKeepsDelay() {
        assertEquals(Action.SCHEDULE_EXACT, SendTimingPolicy.undoDelay(AlarmPolicy.Mode.EXACT))
    }

    @Test fun undoDelayInexactSendsNow() {
        assertEquals(Action.SEND_NOW, SendTimingPolicy.undoDelay(AlarmPolicy.Mode.INEXACT))
    }

    @Test fun decisionFollowsAlarmPolicyForDeniedPermission() {
        val denied = AlarmPolicy.choose(31, false)
        assertEquals(Action.SEND_NOW, SendTimingPolicy.undoDelay(denied))
        assertEquals(Action.PROMPT_THEN_SCHEDULE_INEXACT, SendTimingPolicy.scheduled(denied))
        val granted = AlarmPolicy.choose(31, true)
        assertEquals(Action.SCHEDULE_EXACT, SendTimingPolicy.scheduled(granted))
        assertEquals(Action.SCHEDULE_EXACT, SendTimingPolicy.undoDelay(AlarmPolicy.choose(30, false)))
    }

}
