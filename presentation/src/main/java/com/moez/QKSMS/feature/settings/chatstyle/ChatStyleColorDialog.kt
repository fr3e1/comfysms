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

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.GridLayout
import android.widget.ScrollView
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.common.util.ContrastUtils
import dev.octoshrimpy.quik.common.util.extensions.dpToPx
import dev.octoshrimpy.quik.util.Preferences

/** A swatch grid built from the existing material palette (the same colours the theme picker offers). */
object ChatStyleColorDialog {

    private const val COLUMNS = 5
    private val BACKGROUND_SHADES = listOf(0, 2, 8, 9)

    /** The solid-colour choices for a chat background: light and dark shades of the material palette. */
    fun backgroundPalette(colors: Colors): List<Int> =
        BACKGROUND_SHADES.flatMap { shade -> colors.materialColors.map { hue -> hue[shade] } }

    /** [onSelected] gets the chosen colour, or [Preferences.COLOR_AUTO] from the Auto button (only if [showAuto]). */
    fun show(
        activity: Activity,
        @StringRes title: Int,
        palette: List<Int>,
        selected: Int?,
        showAuto: Boolean,
        onSelected: (Int) -> Unit
    ) {
        val grid = GridLayout(activity).apply {
            columnCount = COLUMNS
            val pad = 16.dpToPx(activity)
            setPadding(pad, pad, pad, pad)
        }
        val scroll = ScrollView(activity).apply { addView(grid) }

        val builder = AlertDialog.Builder(activity)
            .setTitle(title)
            .setView(scroll)
            .setNegativeButton(android.R.string.cancel, null)
        if (showAuto) {
            builder.setNeutralButton(R.string.comfy_bubble_color_auto) { _, _ -> onSelected(Preferences.COLOR_AUTO) }
        }
        val dialog = builder.create()

        val size = 44.dpToPx(activity)
        val margin = 6.dpToPx(activity)
        val stroke = 3.dpToPx(activity)
        palette.forEach { color ->
            val swatch = View(activity).apply {
                layoutParams = GridLayout.LayoutParams().apply {
                    width = size
                    height = size
                    setMargins(margin, margin, margin, margin)
                }
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL
                    setColor(color)
                    if (color == selected) setStroke(stroke, ContrastUtils.textColorFor(color))
                }
                contentDescription = activity.getString(
                    R.string.comfy_color_swatch_description, String.format("#%06X", color and 0xFFFFFF))
                setOnClickListener {
                    dialog.dismiss()
                    onSelected(color)
                }
            }
            grid.addView(swatch)
        }

        dialog.show()
    }

}
