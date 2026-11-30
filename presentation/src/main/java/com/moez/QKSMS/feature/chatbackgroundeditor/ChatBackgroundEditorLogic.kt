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

import dev.octoshrimpy.quik.feature.chatbackground.BackgroundCrop
import dev.octoshrimpy.quik.util.Preferences
import kotlin.math.roundToInt

/** Which editor rows are shown. Pure so the visibility rules (contract 13.4) are unit tested. */
data class EditorRows(
    val mode: Boolean = true,
    val chooseImage: Boolean,
    val removeImage: Boolean,
    val dim: Boolean,
    val blur: Boolean,
    val zoom: Boolean,
    val resetPosition: Boolean,
    val autoDim: Boolean,
    val matchColors: Boolean,
    val resetToGlobal: Boolean
)

object ChatBackgroundEditorLogic {

    const val SLIDER_STEP_MS = 16L
    const val ARG_THREAD_ID = "threadId"
    const val ZOOM_PERCENT_MIN = 100
    const val ZOOM_PERCENT_MAX = 300

    /** The value stored in the controller args for [threadId]. */
    fun encodeThreadId(threadId: Long): Long = scopeId(threadId)

    /** Reads the id back from the args. A missing id throws: a restored editor must never silently edit the global background. */
    fun decodeThreadId(hasArg: Boolean, value: Long): Long {
        check(hasArg) { "chat background editor restored without a thread id" }
        return scopeId(value)
    }

    /** True when choosing [newMode] would delete the image this scope currently has. */
    fun needsDropConfirmation(currentMode: Int, newMode: Int): Boolean =
        currentMode == Preferences.CHAT_BG_IMAGE && dropsImage(newMode)

    /** Largest power-of-two sample size that keeps the decoded long edge at or above [targetLongEdge]. */
    fun previewSampleSize(width: Int, height: Int, targetLongEdge: Int): Int {
        val longest = maxOf(width, height)
        var sample = 1
        while (targetLongEdge > 0 && longest / (sample * 2) >= targetLongEdge) sample *= 2
        return sample
    }

    /** The blur radius on the 1/4-scale preview bitmap, scaled from the renderer's 1080 px long edge. */
    fun previewBlurRadius(blur: Int, previewLongEdge: Int): Int {
        if (blur <= 0) return 0
        return maxOf(1, (blur.toLong() * previewLongEdge / BackgroundCrop.MAX_RENDER_LONG_EDGE).toInt())
    }

    /** The scope the editor edits: 0 is the global background, a negative id is treated as 0 everywhere. */
    fun scopeId(threadId: Long): Long = maxOf(threadId, 0L)

    /**
     * [scopeMode] is the scope's own mode (CHAT_BG_INHERIT for a chat that uses the global one), [effectiveMode] the
     * mode after resolving Inherit. Image controls follow the scope's own mode; the opt-ins follow the effective one.
     */
    fun rows(threadId: Long, scopeMode: Int, effectiveMode: Int): EditorRows {
        val ownImage = scopeMode == Preferences.CHAT_BG_IMAGE
        val effectiveImage = effectiveMode == Preferences.CHAT_BG_IMAGE
        return EditorRows(
            chooseImage = ownImage,
            removeImage = ownImage,
            dim = ownImage,
            blur = ownImage,
            zoom = ownImage,
            resetPosition = ownImage,
            autoDim = effectiveImage,
            matchColors = effectiveImage,
            resetToGlobal = scopeId(threadId) > 0
        )
    }

    /** The modes offered in the Mode dialog; "Use global" only exists for a chat. */
    fun modeOptions(threadId: Long): List<Int> {
        val own = listOf(
            Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_SOLID, Preferences.CHAT_BG_GRADIENT, Preferences.CHAT_BG_IMAGE)
        return if (scopeId(threadId) > 0) listOf(Preferences.CHAT_BG_INHERIT) + own else own
    }

    /** True when choosing [mode] drops this scope's stored image (everything except staying on Image). */
    fun dropsImage(mode: Int): Boolean = mode != Preferences.CHAT_BG_IMAGE

    fun tristateOptions(): List<Int> =
        listOf(Preferences.TRISTATE_INHERIT, Preferences.TRISTATE_OFF, Preferences.TRISTATE_ON)

    fun zoomToPercent(zoom: Float): Int =
        (zoom.coerceIn(Preferences.CHAT_BG_ZOOM_MIN, Preferences.CHAT_BG_ZOOM_MAX) * 100f).roundToInt()

    fun percentToZoom(percent: Int): Float =
        (percent.coerceIn(ZOOM_PERCENT_MIN, ZOOM_PERCENT_MAX) / 100f)

    fun clampDim(value: Int): Int = value.coerceIn(0, Preferences.CHAT_BG_DIM_MAX)

    fun clampBlur(value: Int): Int = value.coerceIn(0, Preferences.CHAT_BG_BLUR_MAX)

    /** ConstraintLayout dimensionRatio for the preview: the window aspect through the same sizing the crop uses. */
    fun previewRatio(renderW: Int, renderH: Int): String = "${maxOf(renderW, 1)}:${maxOf(renderH, 1)}"

    /** Global opt-in switches only hold OFF or ON. */
    fun globalTristate(enabled: Boolean): Int = if (enabled) Preferences.TRISTATE_ON else Preferences.TRISTATE_OFF
}
