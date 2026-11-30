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

import dev.octoshrimpy.quik.feature.compose.EnterKeyPolicy.Action
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Test

class EnterKeyPolicyTest {

    private val keys = listOf(EnterKeyPolicy.KEYCODE_ENTER, EnterKeyPolicy.KEYCODE_NUMPAD_ENTER)

    @Test fun keyCodesMatchAndroid() {
        assertEquals(66, EnterKeyPolicy.KEYCODE_ENTER)
        assertEquals(160, EnterKeyPolicy.KEYCODE_NUMPAD_ENTER)
        assertEquals(4, EnterKeyPolicy.IME_ACTION_SEND)
    }

    @Test fun newlineModePassesEverything() {
        for (key in keys + 29) for (down in listOf(true, false)) for (shift in listOf(true, false))
            assertEquals(Action.PASS, EnterKeyPolicy.onKey(Preferences.ENTER_NEWLINE, key, down, shift))
        assertEquals(Action.PASS, EnterKeyPolicy.onEditorAction(Preferences.ENTER_NEWLINE, EnterKeyPolicy.IME_ACTION_SEND))
    }

    @Test fun sendModeEnterDownSends() {
        for (key in keys)
            assertEquals(Action.SEND, EnterKeyPolicy.onKey(Preferences.ENTER_SEND, key, true, false))
    }

    @Test fun sendModeShiftEnterInsertsNewline() {
        for (key in keys)
            assertEquals(Action.INSERT_NEWLINE, EnterKeyPolicy.onKey(Preferences.ENTER_SEND, key, true, true))
    }

    @Test fun sendModeEnterUpIsConsumed() {
        for (key in keys) for (shift in listOf(true, false))
            assertEquals(Action.CONSUME, EnterKeyPolicy.onKey(Preferences.ENTER_SEND, key, false, shift))
    }

    @Test fun sendModeOtherKeysPass() {
        assertEquals(Action.PASS, EnterKeyPolicy.onKey(Preferences.ENTER_SEND, 29, true, false))
        assertEquals(Action.PASS, EnterKeyPolicy.onKey(Preferences.ENTER_SEND, 29, false, true))
    }

    @Test fun selectionRangeIsOrdered() {
        assertEquals(Pair(2, 5), EnterKeyPolicy.selectionRange(2, 5))
        assertEquals(Pair(2, 5), EnterKeyPolicy.selectionRange(5, 2))
        assertEquals(Pair(3, 3), EnterKeyPolicy.selectionRange(3, 3))
        assertEquals(Pair(0, 0), EnterKeyPolicy.selectionRange(-1, -1))
    }

    @Test fun unknownModePasses() {
        assertEquals(Action.PASS, EnterKeyPolicy.onKey(99, EnterKeyPolicy.KEYCODE_ENTER, true, false))
        assertEquals(Action.PASS, EnterKeyPolicy.onEditorAction(99, EnterKeyPolicy.IME_ACTION_SEND))
    }

    @Test fun editorActionSendOnlyForSendMode() {
        assertEquals(Action.SEND, EnterKeyPolicy.onEditorAction(Preferences.ENTER_SEND, EnterKeyPolicy.IME_ACTION_SEND))
        assertEquals(Action.PASS, EnterKeyPolicy.onEditorAction(Preferences.ENTER_SEND, 6))
    }

}
