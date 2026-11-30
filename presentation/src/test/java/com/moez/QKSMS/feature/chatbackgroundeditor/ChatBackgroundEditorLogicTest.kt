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
package dev.octoshrimpy.quik.feature.chatbackgroundeditor

import dev.octoshrimpy.quik.feature.chatbackground.BackgroundResolver
import dev.octoshrimpy.quik.feature.chatbackground.BackgroundSettings
import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatBackgroundEditorLogicTest {

    private fun settings(mode: Int, autoDim: Int = Preferences.TRISTATE_OFF, matchColors: Int = Preferences.TRISTATE_OFF) =
        BackgroundSettings(mode, 0, 1L, 10, 5, 0.5f, 0.5f, 1f, 0.6f, 0xFF204060.toInt(), autoDim, matchColors)

    @Test fun scopeIdTreatsNegativeAsGlobal() {
        assertEquals(0L, ChatBackgroundEditorLogic.scopeId(-5))
        assertEquals(0L, ChatBackgroundEditorLogic.scopeId(0))
        assertEquals(7L, ChatBackgroundEditorLogic.scopeId(7))
    }

    @Test fun imageControlsFollowTheScopesOwnMode() {
        val own = ChatBackgroundEditorLogic.rows(5, Preferences.CHAT_BG_IMAGE, Preferences.CHAT_BG_IMAGE)
        assertTrue(own.chooseImage && own.removeImage && own.dim && own.blur && own.zoom && own.resetPosition)

        // a chat that uses the global image adjusts it in the global editor
        val inherited = ChatBackgroundEditorLogic.rows(5, Preferences.CHAT_BG_INHERIT, Preferences.CHAT_BG_IMAGE)
        assertFalse(inherited.chooseImage || inherited.removeImage || inherited.dim || inherited.blur ||
            inherited.zoom || inherited.resetPosition)
    }

    @Test fun optInsFollowTheEffectiveMode() {
        val inherited = ChatBackgroundEditorLogic.rows(5, Preferences.CHAT_BG_INHERIT, Preferences.CHAT_BG_IMAGE)
        assertTrue(inherited.autoDim && inherited.matchColors)

        val solid = ChatBackgroundEditorLogic.rows(5, Preferences.CHAT_BG_SOLID, Preferences.CHAT_BG_SOLID)
        assertFalse(solid.autoDim || solid.matchColors)

        // an own non-image mode over a global image: no opt-ins either
        val overridden = ChatBackgroundEditorLogic.rows(5, Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_NONE)
        assertFalse(overridden.autoDim || overridden.matchColors)
    }

    @Test fun resetToGlobalOnlyForChats() {
        assertTrue(ChatBackgroundEditorLogic.rows(3, Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_NONE).resetToGlobal)
        assertFalse(ChatBackgroundEditorLogic.rows(0, Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_NONE).resetToGlobal)
        assertFalse(ChatBackgroundEditorLogic.rows(-1, Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_NONE).resetToGlobal)
    }

    @Test fun useGlobalModeOnlyForChats() {
        assertEquals(
            listOf(Preferences.CHAT_BG_INHERIT, Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_SOLID,
                Preferences.CHAT_BG_GRADIENT, Preferences.CHAT_BG_IMAGE),
            ChatBackgroundEditorLogic.modeOptions(9))
        assertEquals(
            listOf(Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_SOLID, Preferences.CHAT_BG_GRADIENT, Preferences.CHAT_BG_IMAGE),
            ChatBackgroundEditorLogic.modeOptions(0))
    }

    @Test fun leavingImageModeDropsTheImage() {
        assertTrue(ChatBackgroundEditorLogic.dropsImage(Preferences.CHAT_BG_INHERIT))
        assertTrue(ChatBackgroundEditorLogic.dropsImage(Preferences.CHAT_BG_NONE))
        assertTrue(ChatBackgroundEditorLogic.dropsImage(Preferences.CHAT_BG_SOLID))
        assertTrue(ChatBackgroundEditorLogic.dropsImage(Preferences.CHAT_BG_GRADIENT))
        assertFalse(ChatBackgroundEditorLogic.dropsImage(Preferences.CHAT_BG_IMAGE))
    }

    @Test fun zoomSliderRoundTripsAndClamps() {
        assertEquals(100, ChatBackgroundEditorLogic.zoomToPercent(1f))
        assertEquals(250, ChatBackgroundEditorLogic.zoomToPercent(2.5f))
        assertEquals(300, ChatBackgroundEditorLogic.zoomToPercent(9f))
        assertEquals(100, ChatBackgroundEditorLogic.zoomToPercent(0.2f))
        assertEquals(1f, ChatBackgroundEditorLogic.percentToZoom(0), 0f)
        assertEquals(3f, ChatBackgroundEditorLogic.percentToZoom(999), 0f)
        assertEquals(1.5f, ChatBackgroundEditorLogic.percentToZoom(150), 0.0001f)
    }

    @Test fun dimAndBlurClamp() {
        assertEquals(0, ChatBackgroundEditorLogic.clampDim(-4))
        assertEquals(80, ChatBackgroundEditorLogic.clampDim(200))
        assertEquals(0, ChatBackgroundEditorLogic.clampBlur(-1))
        assertEquals(25, ChatBackgroundEditorLogic.clampBlur(26))
    }

    @Test fun previewRatioIsNeverZero() {
        assertEquals("1080:1920", ChatBackgroundEditorLogic.previewRatio(1080, 1920))
        assertEquals("1:1", ChatBackgroundEditorLogic.previewRatio(0, 0))
    }

    @Test fun globalOptInsAreOffOrOn() {
        assertEquals(Preferences.TRISTATE_ON, ChatBackgroundEditorLogic.globalTristate(true))
        assertEquals(Preferences.TRISTATE_OFF, ChatBackgroundEditorLogic.globalTristate(false))
        assertEquals(
            listOf(Preferences.TRISTATE_INHERIT, Preferences.TRISTATE_OFF, Preferences.TRISTATE_ON),
            ChatBackgroundEditorLogic.tristateOptions())
    }

    @Test fun stateCarriesScopeRowsAndEffective() {
        val global = settings(Preferences.CHAT_BG_IMAGE)
        val chat = settings(Preferences.CHAT_BG_INHERIT, Preferences.TRISTATE_ON)
        val effective = BackgroundResolver.resolve(4, global, chat)
        val state = ChatBackgroundEditorState.of(4, chat, effective)
        assertEquals(4L, state.threadId)
        assertEquals(chat, state.scope)
        assertEquals(0L, state.effective?.sourceThreadId)
        assertTrue(state.effective?.autoDim == true)
        assertTrue(state.rows?.autoDim == true)
        assertFalse(state.rows?.dim == true)
    }

    @Test fun stateForNegativeIdIsTheGlobalScope() {
        val global = settings(Preferences.CHAT_BG_IMAGE)
        val state = ChatBackgroundEditorState.of(-3, global, BackgroundResolver.resolve(-3, global, null))
        assertEquals(0L, state.threadId)
        assertTrue(state.rows?.dim == true)
        assertFalse(state.rows?.resetToGlobal == true)
    }

    @Test fun threadIdSurvivesTheArgsRoundTrip() {
        val key = ChatBackgroundEditorLogic.ARG_THREAD_ID
        val stored = mapOf(key to ChatBackgroundEditorLogic.encodeThreadId(42))
        assertEquals(42L, ChatBackgroundEditorLogic.decodeThreadId(stored.containsKey(key), stored.getValue(key)))
        assertEquals(0L, ChatBackgroundEditorLogic.decodeThreadId(true, ChatBackgroundEditorLogic.encodeThreadId(-8)))
    }

    @Test(expected = IllegalStateException::class)
    fun missingThreadIdFailsClosed() {
        ChatBackgroundEditorLogic.decodeThreadId(false, 0)
    }

    @Test fun confirmationOnlyWhenAnImageWouldBeDropped() {
        assertTrue(ChatBackgroundEditorLogic.needsDropConfirmation(Preferences.CHAT_BG_IMAGE, Preferences.CHAT_BG_NONE))
        assertTrue(ChatBackgroundEditorLogic.needsDropConfirmation(Preferences.CHAT_BG_IMAGE, Preferences.CHAT_BG_INHERIT))
        assertFalse(ChatBackgroundEditorLogic.needsDropConfirmation(Preferences.CHAT_BG_SOLID, Preferences.CHAT_BG_NONE))
        assertFalse(ChatBackgroundEditorLogic.needsDropConfirmation(Preferences.CHAT_BG_IMAGE, Preferences.CHAT_BG_IMAGE))
    }

    @Test fun previewSampleSizeKeepsTheTargetResolution() {
        assertEquals(1, ChatBackgroundEditorLogic.previewSampleSize(2048, 1536, 1500))
        assertEquals(1, ChatBackgroundEditorLogic.previewSampleSize(2048, 1536, 2000))
        assertEquals(2, ChatBackgroundEditorLogic.previewSampleSize(2048, 1536, 1024))
        assertEquals(2, ChatBackgroundEditorLogic.previewSampleSize(2048, 1536, 600))
        assertEquals(4, ChatBackgroundEditorLogic.previewSampleSize(2048, 1536, 500))
        assertEquals(1, ChatBackgroundEditorLogic.previewSampleSize(300, 200, 1300))
    }

    @Test fun previewBlurScalesWithPreviewSize() {
        assertEquals(0, ChatBackgroundEditorLogic.previewBlurRadius(0, 1300))
        assertEquals(25, ChatBackgroundEditorLogic.previewBlurRadius(25, 1080))
        assertEquals(1, ChatBackgroundEditorLogic.previewBlurRadius(1, 400))
        assertTrue(ChatBackgroundEditorLogic.previewBlurRadius(10, 540) in 4..6)
    }

    @Test fun geometryTicksAreCappedAtOneFrame() {
        assertTrue(ChatBackgroundEditorLogic.SLIDER_STEP_MS <= 16L)
    }
}
