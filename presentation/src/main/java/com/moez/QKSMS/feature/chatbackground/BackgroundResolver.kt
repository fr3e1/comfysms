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

/** Raw values of one scope (global or one thread), as read from the preferences. */
data class BackgroundSettings(
    val mode: Int, val color: Int, val imageVersion: Long, val dim: Int, val blur: Int,
    val focusX: Float, val focusY: Float, val zoom: Float, val luma: Float, val seed: Int,
    val autoDim: Int, val matchColors: Int
)

data class EffectiveBackground(
    val sourceThreadId: Long,                     // 0 = global image/settings, else the thread's own
    val mode: Int,                                // CHAT_BG_NONE/SOLID/GRADIENT/IMAGE (never INHERIT)
    val color: Int, val imageVersion: Long, val dim: Int, val blur: Int,
    val focusX: Float, val focusY: Float, val zoom: Float, val luma: Float, val seed: Int,
    val autoDim: Boolean, val matchColors: Boolean
)

object BackgroundResolver {

    /**
     * threadId <= 0, perThread null, or perThread.mode == CHAT_BG_INHERIT -> global values with sourceThreadId 0;
     * else the thread's values with sourceThreadId = threadId. autoDim/matchColors: the per-thread tristate if
     * perThread != null (and threadId > 0) and it is not INHERIT, else global == TRISTATE_ON. Values are clamped
     * (dim 0..80, blur 0..25, focus 0..1, zoom 1..3); an unknown mode becomes CHAT_BG_NONE.
     */
    fun resolve(threadId: Long, global: BackgroundSettings, perThread: BackgroundSettings?): EffectiveBackground {
        val thread = if (threadId > 0) perThread else null
        val own = thread != null && thread.mode != Preferences.CHAT_BG_INHERIT
        val source = if (own) thread!! else global

        val mode = when (source.mode) {
            Preferences.CHAT_BG_NONE, Preferences.CHAT_BG_SOLID,
            Preferences.CHAT_BG_GRADIENT, Preferences.CHAT_BG_IMAGE -> source.mode
            else -> Preferences.CHAT_BG_NONE
        }

        return EffectiveBackground(
            sourceThreadId = if (own) threadId else 0L,
            mode = mode,
            color = source.color,
            imageVersion = source.imageVersion,
            dim = source.dim.coerceIn(0, Preferences.CHAT_BG_DIM_MAX),
            blur = source.blur.coerceIn(0, Preferences.CHAT_BG_BLUR_MAX),
            focusX = clampUnit(source.focusX),
            focusY = clampUnit(source.focusY),
            zoom = clampZoom(source.zoom),
            luma = source.luma,
            seed = source.seed,
            autoDim = tristate(thread?.autoDim, global.autoDim),
            matchColors = tristate(thread?.matchColors, global.matchColors)
        )
    }

    private fun tristate(perThread: Int?, global: Int): Boolean =
        if (perThread != null && perThread != Preferences.TRISTATE_INHERIT) perThread == Preferences.TRISTATE_ON
        else global == Preferences.TRISTATE_ON

    internal fun clampUnit(value: Float): Float = if (value.isNaN()) 0.5f else value.coerceIn(0f, 1f)

    internal fun clampZoom(value: Float): Float =
        if (value.isNaN()) Preferences.CHAT_BG_ZOOM_MIN
        else value.coerceIn(Preferences.CHAT_BG_ZOOM_MIN, Preferences.CHAT_BG_ZOOM_MAX)
}

object AutoDim {

    /** luma < 0 -> 0; else clamp(round((luma - 0.45) * 100), 0, 40). */
    fun extraPercent(luma: Float): Int {
        if (luma.isNaN() || luma < 0f) return 0
        return Math.round((luma - 0.45f) * 100f).coerceIn(0, 40)
    }

    fun totalPercent(manual: Int, luma: Float, enabled: Boolean): Int =
        minOf(Preferences.CHAT_BG_DIM_MAX,
            manual.coerceIn(0, Preferences.CHAT_BG_DIM_MAX) + (if (enabled) extraPercent(luma) else 0))

    /** round(percent * 255 / 100), 0..255. */
    fun overlayAlpha(percent: Int): Int = ((percent.coerceIn(0, 100) * 255 + 50) / 100)
}
