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
package dev.octoshrimpy.quik.common.bubble

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.drawable.Drawable
import androidx.annotation.ColorInt
import com.google.android.material.shape.CornerFamily
import com.google.android.material.shape.MaterialShapeDrawable
import com.google.android.material.shape.RelativeCornerSize
import com.google.android.material.shape.ShapeAppearanceModel
import dev.octoshrimpy.quik.util.Preferences
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BubbleDrawableFactory @Inject constructor(private val context: Context) {

    /** Radii (dp -> px) are mapped from start/end to absolute left/right corners by [isRtl]. */
    fun create(style: Int, position: BubblePosition, isMe: Boolean, @ColorInt fill: Int, isRtl: Boolean): Drawable {
        val radii = BubbleShapeSpec.radii(style, position, isMe)
        val density = context.resources.displayMetrics.density

        val topLeft = (if (isRtl) radii.topEnd else radii.topStart) * density
        val topRight = (if (isRtl) radii.topStart else radii.topEnd) * density
        val bottomRight = (if (isRtl) radii.bottomStart else radii.bottomEnd) * density
        val bottomLeft = (if (isRtl) radii.bottomEnd else radii.bottomStart) * density

        val builder = ShapeAppearanceModel.builder()
        if (style == Preferences.BUBBLE_STYLE_PILL) {
            // half the height, so one-line bubbles are not pinched
            builder.setAllCorners(CornerFamily.ROUNDED, 0f).setAllCornerSizes(RelativeCornerSize(0.5f))
        } else {
            builder
                .setTopLeftCorner(CornerFamily.ROUNDED, topLeft)
                .setTopRightCorner(CornerFamily.ROUNDED, topRight)
                .setBottomRightCorner(CornerFamily.ROUNDED, bottomRight)
                .setBottomLeftCorner(CornerFamily.ROUNDED, bottomLeft)
        }
        val shape = builder.build()

        return MaterialShapeDrawable(shape).apply { fillColor = ColorStateList.valueOf(fill) }
    }

}
