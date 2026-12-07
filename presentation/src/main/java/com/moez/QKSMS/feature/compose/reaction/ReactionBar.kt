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
package dev.octoshrimpy.quik.feature.compose.reaction

import android.app.Activity
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.TextView
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.motion.Motion
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import dev.octoshrimpy.quik.common.motion.animateAppear
import dev.octoshrimpy.quik.common.util.extensions.dpToPx
import dev.octoshrimpy.quik.reaction.ReactionEmojis
import dev.octoshrimpy.quik.reaction.ReactionText

/** The floating row of quick reactions shown above (or below) a long-pressed message. */
class ReactionBar(private val activity: Activity, private val motionPolicy: MotionPolicy) {

    private var popup: PopupWindow? = null

    val isShowing: Boolean
        get() = popup?.isShowing == true

    fun show(
        anchor: View,
        minTop: Int,
        maxBottom: Int,
        ownEmoji: String?,
        onPick: (String) -> Unit,
        onMore: () -> Unit
    ) {
        dismiss()

        val inflater = LayoutInflater.from(activity)
        val content = inflater.inflate(R.layout.reaction_bar, null)
        val row = content.findViewById<LinearLayout>(R.id.reactionBarRow)
        val more = content.findViewById<ImageView>(R.id.reactionBarMore)

        ReactionEmojis.QUICK.forEach { emoji ->
            val item = inflater.inflate(R.layout.reaction_bar_item, row, false) as TextView
            item.text = emoji
            val own = ownEmoji != null && ReactionText.sameEmoji(emoji, ownEmoji)
            item.contentDescription = activity.getString(
                if (own) R.string.comfy_reaction_remove else R.string.comfy_reaction_react_with, emoji
            )
            if (own) item.setBackgroundResource(R.drawable.reaction_selected_bg)
            item.setOnClickListener {
                dismiss()
                onPick(emoji)
            }
            row.addView(item, row.childCount - 1)
        }
        more.setOnClickListener {
            dismiss()
            onMore()
        }

        val window = PopupWindow(
            content, ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, true
        ).apply {
            isOutsideTouchable = true
            animationStyle = 0
            setBackgroundDrawable(ColorDrawable(0))
        }

        content.measure(
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
        )
        val barWidth = content.measuredWidth
        val barHeight = content.measuredHeight
        val gap = 8.dpToPx(activity)

        val location = IntArray(2)
        anchor.getLocationInWindow(location)

        val placement = ReactionBarPlacement.place(
            location[1], location[1] + anchor.height, barHeight, minTop, maxBottom, gap
        )
        val x = ReactionBarPlacement.x(location[0] + anchor.width / 2, barWidth, anchor.rootView.width, gap)

        popup = window
        window.setOnDismissListener { if (popup === window) popup = null }
        window.showAtLocation(anchor, Gravity.NO_GRAVITY, x, placement.y)

        val translate = if (placement.above) Motion.RECEIVE_TRANSLATE_DP else -Motion.RECEIVE_TRANSLATE_DP
        content.animateAppear(motionPolicy, translate, Motion.MORPH_START_SCALE, baseDuration = Motion.DURATION_SHORT)
    }

    fun dismiss() {
        popup?.dismiss()
        popup = null
    }

}
