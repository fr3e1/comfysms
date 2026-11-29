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

import android.content.Context
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.signature.ObjectKey
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.util.Preferences
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ChatBackgroundRenderer @Inject constructor(
    private val context: Context,
    private val prefs: Preferences,
    private val store: ChatBackgroundStore
) {

    companion object {
        private const val GRADIENT_START_ALPHA = 0x26
    }

    /** Applies the current background to an ImageView placed behind the message list (scaleType centerCrop). */
    fun apply(target: ImageView, theme: Colors.Theme) {
        when (prefs.chatBackground.get()) {
            Preferences.CHAT_BG_SOLID -> show(target, ColorDrawable(prefs.chatBackgroundColor.get()))

            Preferences.CHAT_BG_GRADIENT -> {
                val rgb = theme.theme and 0x00FFFFFF
                show(target, GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf((GRADIENT_START_ALPHA shl 24) or rgb, rgb)
                ))
            }

            Preferences.CHAT_BG_IMAGE -> {
                val file = store.imageFile()
                if (file.isFile) {
                    target.visibility = View.VISIBLE
                    Glide.with(target)
                        .load(file)
                        .signature(ObjectKey(prefs.chatBackgroundImageVersion.get()))
                        .diskCacheStrategy(DiskCacheStrategy.NONE)
                        .centerCrop()
                        .into(target)
                } else {
                    hide(target)
                }
            }

            else -> hide(target)
        }
    }

    /** Keeps timestamps readable over a busy image: a soft dark shadow, only while the background is an image. */
    fun styleTimestamp(view: TextView) {
        if (prefs.chatBackground.get() == Preferences.CHAT_BG_IMAGE) {
            view.setShadowLayer(4f * view.resources.displayMetrics.density, 0f, 0f, 0xCC000000.toInt())
        } else {
            view.setShadowLayer(0f, 0f, 0f, 0)
        }
    }

    private fun show(target: ImageView, drawable: android.graphics.drawable.Drawable) {
        Glide.with(target).clear(target)
        target.setImageDrawable(drawable)
        target.visibility = View.VISIBLE
    }

    private fun hide(target: ImageView) {
        Glide.with(target).clear(target)
        target.setImageDrawable(null)
        target.visibility = View.GONE
    }

}
