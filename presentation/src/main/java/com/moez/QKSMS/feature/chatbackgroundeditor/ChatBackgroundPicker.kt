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

import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts

/**
 * The system photo picker choice for background images (ADR-040/042). Pure: the controller builds the intent with
 * `contract().createIntent(context, request())` and reads the result with `contract().parseResult(resultCode, data)`.
 * Where no photo picker exists AndroidX falls back to ACTION_OPEN_DOCUMENT; no media permission is needed.
 */
object ChatBackgroundPicker {

    fun contract(): ActivityResultContracts.PickVisualMedia = ActivityResultContracts.PickVisualMedia()

    fun request(): PickVisualMediaRequest = PickVisualMediaRequest.Builder()
        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly)
        .build()
}
