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

import dev.octoshrimpy.quik.feature.chatbackground.BackgroundSettings
import dev.octoshrimpy.quik.feature.chatbackground.EffectiveBackground
import dev.octoshrimpy.quik.util.Preferences

/**
 * What the editor shows. [scope] holds the raw values of the scope being edited (the global ones for threadId 0),
 * [effective] the resolved background the chat actually uses.
 */
data class ChatBackgroundEditorState(
    val threadId: Long = 0,
    val scope: BackgroundSettings = BackgroundSettings(
        Preferences.CHAT_BG_NONE, 0, 0L, 0, 0, 0.5f, 0.5f, Preferences.CHAT_BG_ZOOM_MIN,
        Preferences.CHAT_BG_LUMA_UNKNOWN, Preferences.CHAT_BG_SEED_NONE, Preferences.TRISTATE_OFF, Preferences.TRISTATE_OFF),
    val effective: EffectiveBackground? = null,
    val rows: EditorRows? = null
) {
    companion object {
        fun of(threadId: Long, scope: BackgroundSettings, effective: EffectiveBackground) = ChatBackgroundEditorState(
            threadId = ChatBackgroundEditorLogic.scopeId(threadId),
            scope = scope,
            effective = effective,
            rows = ChatBackgroundEditorLogic.rows(threadId, scope.mode, effective.mode))
    }
}
