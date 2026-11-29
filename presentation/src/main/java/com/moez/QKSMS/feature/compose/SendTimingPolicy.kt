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

import dev.octoshrimpy.quik.manager.AlarmPolicy

/** What to do with a send that needs an alarm (scheduled send or undo delay) given the exact-alarm mode (ADR-029). */
object SendTimingPolicy {

    enum class Action { SCHEDULE_EXACT, PROMPT_THEN_SCHEDULE_INEXACT, SEND_NOW }

    fun scheduled(mode: AlarmPolicy.Mode): Action = when (mode) {
        AlarmPolicy.Mode.EXACT -> Action.SCHEDULE_EXACT
        AlarmPolicy.Mode.INEXACT -> Action.PROMPT_THEN_SCHEDULE_INEXACT
    }

    fun undoDelay(mode: AlarmPolicy.Mode): Action = when (mode) {
        AlarmPolicy.Mode.EXACT -> Action.SCHEDULE_EXACT
        AlarmPolicy.Mode.INEXACT -> Action.SEND_NOW
    }

}
