/*
 * Copyright (C) 2026 ComfySMS contributors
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
package dev.octoshrimpy.quik.common.util.extensions

import android.view.View
import android.view.ViewGroup
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import dev.octoshrimpy.quik.R

/** The padding and margins a view had when [applySystemBarInsets] was first called on it. */
private class InitialSpacing(
    val paddingLeft: Int, val paddingTop: Int, val paddingRight: Int, val paddingBottom: Int,
    val marginLeft: Int, val marginTop: Int, val marginRight: Int, val marginBottom: Int
)

/**
 * Pads (or, if [asMargin], sets margins on) the chosen sides by system bars + display cutout insets, on top of the
 * view's initial padding/margins recorded on first call (stored in a view tag). ime=true: bottom uses
 * max(navigationBars, ime). Idempotent; requests insets if already attached.
 */
fun View.applySystemBarInsets(
    top: Boolean = false,
    bottom: Boolean = false,
    start: Boolean = false,
    end: Boolean = false,
    ime: Boolean = false,
    asMargin: Boolean = false
) {
    val initial = (getTag(R.id.comfy_initial_spacing) as? InitialSpacing) ?: run {
        val lp = layoutParams as? ViewGroup.MarginLayoutParams
        InitialSpacing(
            paddingLeft, paddingTop, paddingRight, paddingBottom,
            lp?.leftMargin ?: 0, lp?.topMargin ?: 0, lp?.rightMargin ?: 0, lp?.bottomMargin ?: 0
        ).also { setTag(R.id.comfy_initial_spacing, it) }
    }

    ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
        val bars = windowInsets.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
        )
        val imeBottom = if (ime) windowInsets.getInsets(WindowInsetsCompat.Type.ime()).bottom else 0
        val isRtl = view.layoutDirection == View.LAYOUT_DIRECTION_RTL

        val topInset = if (top) bars.top else 0
        val bottomInset = if (bottom) maxOf(bars.bottom, imeBottom) else 0

        // start/end flags follow the layout direction, so map them to the physical left/right insets
        val leftInset = if (isRtl) (if (end) bars.left else 0) else (if (start) bars.left else 0)
        val rightInset = if (isRtl) (if (start) bars.right else 0) else (if (end) bars.right else 0)

        if (asMargin) {
            (view.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                lp.leftMargin = initial.marginLeft + leftInset
                lp.topMargin = initial.marginTop + topInset
                lp.rightMargin = initial.marginRight + rightInset
                lp.bottomMargin = initial.marginBottom + bottomInset
                view.layoutParams = lp
            }
        } else {
            view.setPadding(
                initial.paddingLeft + leftInset,
                initial.paddingTop + topInset,
                initial.paddingRight + rightInset,
                initial.paddingBottom + bottomInset
            )
        }
        windowInsets
    }

    if (isAttachedToWindow) {
        ViewCompat.requestApplyInsets(this)
    } else {
        addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) {
                v.removeOnAttachStateChangeListener(this)
                ViewCompat.requestApplyInsets(v)
            }

            override fun onViewDetachedFromWindow(v: View) = Unit
        })
    }
}
