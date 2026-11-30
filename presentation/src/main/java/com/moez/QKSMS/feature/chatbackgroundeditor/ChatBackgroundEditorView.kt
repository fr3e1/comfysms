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

import android.net.Uri
import dev.octoshrimpy.quik.common.base.QkViewContract
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundImportError
import io.reactivex.Observable

interface ChatBackgroundEditorView : QkViewContract<ChatBackgroundEditorState> {

    /** 0 = the global background; any negative id is treated as 0. */
    val threadId: Long

    /** CHAT_BG_INHERIT (chat only), CHAT_BG_NONE or CHAT_BG_GRADIENT. Solid goes through [solidColorSelected], images through [imagePicked]. */
    fun modeSelected(): Observable<Int>
    fun solidColorSelected(): Observable<Int>
    fun imagePicked(): Observable<Uri>
    fun imageRemoved(): Observable<Unit>

    /** Values persisted when the user lets go of a slider or the preview. */
    fun dimCommitted(): Observable<Int>
    fun blurCommitted(): Observable<Int>
    fun zoomCommitted(): Observable<Float>
    fun focusCommitted(): Observable<Pair<Float, Float>>

    /** TRISTATE_OFF / TRISTATE_ON for the global scope; also TRISTATE_INHERIT for a chat. */
    fun autoDimSelected(): Observable<Int>
    fun matchColorsSelected(): Observable<Int>
    fun resetToGlobalConfirmed(): Observable<Unit>

    fun showImportError(error: ChatBackgroundImportError)
}
