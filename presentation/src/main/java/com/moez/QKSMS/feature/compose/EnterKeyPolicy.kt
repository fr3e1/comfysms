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

import dev.octoshrimpy.quik.util.Preferences

object EnterKeyPolicy {

    enum class Action { SEND, INSERT_NEWLINE, CONSUME, PASS }

    const val KEYCODE_ENTER = 66
    const val KEYCODE_NUMPAD_ENTER = 160
    const val IME_ACTION_SEND = 4

    /**
     * ENTER_NEWLINE -> PASS always. ENTER_SEND + (ENTER|NUMPAD_ENTER): keyDown && !shift -> SEND;
     * keyDown && shift -> INSERT_NEWLINE; keyUp -> CONSUME. Other keys -> PASS.
     */
    fun onKey(enterBehavior: Int, keyCode: Int, isKeyDown: Boolean, isShiftPressed: Boolean): Action {
        if (enterBehavior != Preferences.ENTER_SEND) return Action.PASS
        if (keyCode != KEYCODE_ENTER && keyCode != KEYCODE_NUMPAD_ENTER) return Action.PASS
        return when {
            !isKeyDown -> Action.CONSUME
            isShiftPressed -> Action.INSERT_NEWLINE
            else -> Action.SEND
        }
    }

    /** Ordered (start, end) of a selection; the cursor may be before the anchor (backward selection) or unset (-1). */
    fun selectionRange(selectionStart: Int, selectionEnd: Int): Pair<Int, Int> =
        Pair(minOf(selectionStart, selectionEnd).coerceAtLeast(0), maxOf(selectionStart, selectionEnd).coerceAtLeast(0))

    /** ENTER_SEND && actionId == IME_ACTION_SEND -> SEND, else PASS. */
    fun onEditorAction(enterBehavior: Int, actionId: Int): Action =
        if (enterBehavior == Preferences.ENTER_SEND && actionId == IME_ACTION_SEND) Action.SEND else Action.PASS

}
