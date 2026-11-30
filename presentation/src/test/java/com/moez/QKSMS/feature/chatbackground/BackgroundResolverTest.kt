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
package dev.octoshrimpy.quik.feature.chatbackground

import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackgroundResolverTest {

    private fun settings(
        mode: Int = Preferences.CHAT_BG_NONE, color: Int = 0xFF112233.toInt(), version: Long = 1L, dim: Int = 0,
        blur: Int = 0, fx: Float = 0.5f, fy: Float = 0.5f, zoom: Float = 1f, luma: Float = -1f, seed: Int = 0,
        autoDim: Int = Preferences.TRISTATE_OFF, match: Int = Preferences.TRISTATE_OFF
    ) = BackgroundSettings(mode, color, version, dim, blur, fx, fy, zoom, luma, seed, autoDim, match)

    private val global = settings(mode = Preferences.CHAT_BG_IMAGE, color = 0xFF010101.toInt(), version = 7L, dim = 10)

    @Test fun inheritUsesGlobalValuesAndSource0() {
        val thread = settings(mode = Preferences.CHAT_BG_INHERIT, dim = 50)
        val e = BackgroundResolver.resolve(5, global, thread)
        assertEquals(0L, e.sourceThreadId)
        assertEquals(Preferences.CHAT_BG_IMAGE, e.mode)
        assertEquals(10, e.dim)
        assertEquals(7L, e.imageVersion)
    }

    @Test fun eachOwnModeUsesTheThreadsValues() {
        for (mode in listOf(Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_SOLID,
            Preferences.CHAT_BG_GRADIENT, Preferences.CHAT_BG_IMAGE)) {
            val e = BackgroundResolver.resolve(5, global, settings(mode = mode, color = 0xFF445566.toInt(), dim = 30, version = 9L))
            assertEquals(5L, e.sourceThreadId)
            assertEquals(mode, e.mode)
            assertEquals(0xFF445566.toInt(), e.color)
            assertEquals(30, e.dim)
            assertEquals(9L, e.imageVersion)
        }
    }

    @Test fun nullPerThreadUsesGlobal() {
        val e = BackgroundResolver.resolve(5, global, null)
        assertEquals(0L, e.sourceThreadId)
        assertEquals(Preferences.CHAT_BG_IMAGE, e.mode)
    }

    @Test fun threadIdZeroAndNegativeResolveToGlobal() {
        val thread = settings(mode = Preferences.CHAT_BG_SOLID, autoDim = Preferences.TRISTATE_ON)
        for (id in listOf(0L, -5L)) {
            val e = BackgroundResolver.resolve(id, global, thread)
            assertEquals(0L, e.sourceThreadId)
            assertEquals(Preferences.CHAT_BG_IMAGE, e.mode)
            assertFalse(e.autoDim)
        }
    }

    @Test fun tristatesDefaultToOffEverywhere() {
        val e = BackgroundResolver.resolve(5, global, settings(mode = Preferences.CHAT_BG_IMAGE,
            autoDim = Preferences.TRISTATE_INHERIT, match = Preferences.TRISTATE_INHERIT))
        assertFalse(e.autoDim)
        assertFalse(e.matchColors)
    }

    @Test fun tristateInheritFollowsGlobal() {
        val on = global.copy(autoDim = Preferences.TRISTATE_ON, matchColors = Preferences.TRISTATE_ON)
        val e = BackgroundResolver.resolve(5, on, settings(mode = Preferences.CHAT_BG_IMAGE,
            autoDim = Preferences.TRISTATE_INHERIT, match = Preferences.TRISTATE_INHERIT))
        assertTrue(e.autoDim)
        assertTrue(e.matchColors)
    }

    @Test fun tristateThreadOverridesGlobalBothWays() {
        val on = global.copy(autoDim = Preferences.TRISTATE_ON, matchColors = Preferences.TRISTATE_OFF)
        val e = BackgroundResolver.resolve(5, on, settings(mode = Preferences.CHAT_BG_IMAGE,
            autoDim = Preferences.TRISTATE_OFF, match = Preferences.TRISTATE_ON))
        assertFalse(e.autoDim)
        assertTrue(e.matchColors)
    }

    @Test fun threadTristateAppliesEvenWhenModeInherits() {
        val e = BackgroundResolver.resolve(5, global, settings(mode = Preferences.CHAT_BG_INHERIT,
            autoDim = Preferences.TRISTATE_ON))
        assertEquals(0L, e.sourceThreadId)
        assertTrue(e.autoDim)
    }

    @Test fun valuesAreClamped() {
        val e = BackgroundResolver.resolve(0, settings(mode = Preferences.CHAT_BG_IMAGE, dim = 200, blur = 99,
            fx = -1f, fy = 4f, zoom = 9f), null)
        assertEquals(80, e.dim)
        assertEquals(25, e.blur)
        assertEquals(0f, e.focusX, 0f)
        assertEquals(1f, e.focusY, 0f)
        assertEquals(3f, e.zoom, 0f)
        val low = BackgroundResolver.resolve(0, settings(mode = Preferences.CHAT_BG_IMAGE, dim = -4, blur = -1, zoom = 0.1f), null)
        assertEquals(0, low.dim)
        assertEquals(0, low.blur)
        assertEquals(1f, low.zoom, 0f)
    }

    @Test fun unknownModeBecomesNone() {
        assertEquals(Preferences.CHAT_BG_NONE, BackgroundResolver.resolve(0, settings(mode = 42), null).mode)
        assertEquals(Preferences.CHAT_BG_NONE,
            BackgroundResolver.resolve(5, global, settings(mode = 42)).mode)
        // an Inherit that reaches the global side is never returned
        assertEquals(Preferences.CHAT_BG_NONE,
            BackgroundResolver.resolve(5, settings(mode = Preferences.CHAT_BG_INHERIT), null).mode)
    }
}
