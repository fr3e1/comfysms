/*
 * Copyright (C) 2017 Moez Bhatti <moez.bhatti@gmail.com>
 *
 * This file is part of QKSMS.
 *
 * QKSMS is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QKSMS is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QKSMS.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.common.widget

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.AttributeSet
import android.view.LayoutInflater
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import dev.octoshrimpy.quik.common.util.extensions.getColorCompat
import dev.octoshrimpy.quik.common.util.extensions.resolveThemeColor
import dev.octoshrimpy.quik.common.util.extensions.setBackgroundTint
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.databinding.GroupAvatarViewBinding
import dev.octoshrimpy.quik.feature.conversations.ListDisplay
import dev.octoshrimpy.quik.model.Recipient

class GroupAvatarView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : ConstraintLayout(context, attrs) {

    private var layout: GroupAvatarViewBinding =
        GroupAvatarViewBinding.inflate(LayoutInflater.from(context), this)

    var recipients: List<Recipient> = ArrayList()
        set(value) {
            // Recycled rows can hand us Realm rows that were deleted by a sync: never read those
            field = ListDisplay.keepValid(value) { it.isValid }
                .sortedWith(compareByDescending { contact -> contact.contact?.lookupKey })
            updateView()
        }

    /** Sets the shape (Preferences.AVATAR_SHAPE_*) of both avatars and of the cut-out frame around the front one. */
    fun setShape(shape: Int) {
        layout.avatar1.setShape(shape)
        layout.avatar2.setShape(shape)
        // Only the frame depends on the shape; recipients are rendered by their own setter (they may be stale here)
        applyFrameShape()
    }

    override fun onFinishInflate() {
        super.onFinishInflate()

        if (!isInEditMode) {
            updateView()
        }
    }

    private fun applyFrameShape() {
        val corner = ListDisplay.avatarCornerDp(layout.avatar1.appliedShape)
        if (corner == null) {
            layout.avatar1Frame.setBackgroundResource(R.drawable.circle)
        } else {
            layout.avatar1Frame.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                // The frame pads the avatar by 4 dp, so its corner is that much larger
                cornerRadius = (corner + 4f) * resources.displayMetrics.density
                setColor(Color.WHITE)
            }
        }
        applyFrameTint()
    }

    private fun applyFrameTint() {
        layout.avatar1Frame.setBackgroundTint(when (recipients.size > 1) {
            true -> context.resolveThemeColor(android.R.attr.windowBackground)
            false -> context.getColorCompat(android.R.color.transparent)
        })
        layout.avatar1Frame.updateLayoutParams<LayoutParams> {
            matchConstraintPercentWidth = if (recipients.size > 1) 0.75f else 1.0f
        }
        layout.avatar2.isVisible = recipients.size > 1
    }

    private fun updateView() {
        applyFrameShape()
        recipients.getOrNull(0).run(layout.avatar1::setRecipient)
        recipients.getOrNull(1).run(layout.avatar2::setRecipient)
    }

}
