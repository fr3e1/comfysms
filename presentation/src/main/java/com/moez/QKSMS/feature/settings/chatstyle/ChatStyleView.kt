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
package dev.octoshrimpy.quik.feature.settings.chatstyle

import android.net.Uri
import dev.octoshrimpy.quik.common.base.QkViewContract
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundImportError
import io.reactivex.Observable

interface ChatStyleView : QkViewContract<ChatStyleState> {

    fun bubbleStyleSelected(): Observable<Int>
    fun incomingColorSelected(): Observable<Int>
    fun outgoingColorSelected(): Observable<Int>

    /** One of CHAT_BG_NONE, CHAT_BG_SOLID, CHAT_BG_GRADIENT. Images go through [imagePicked]. */
    fun backgroundModeSelected(): Observable<Int>
    fun backgroundColorSelected(): Observable<Int>
    fun imagePicked(): Observable<Uri>
    fun imageRemoved(): Observable<Unit>

    fun timestampModeSelected(): Observable<Int>
    fun avatarsInChatToggled(): Observable<Boolean>

    fun showImportError(error: ChatBackgroundImportError)

}
