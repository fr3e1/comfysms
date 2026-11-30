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
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.View
import android.widget.ImageView
import android.widget.TextView
import androidx.appcompat.app.AppCompatDelegate
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.bumptech.glide.load.resource.bitmap.DownsampleStrategy
import com.bumptech.glide.request.target.Target
import com.bumptech.glide.signature.ObjectKey
import dev.octoshrimpy.quik.common.theme.DynamicPalette
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Observable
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

    /** The background of [threadId] after resolving Inherit; threadId <= 0 is the global background. */
    fun effective(threadId: Long): EffectiveBackground {
        val t = maxOf(threadId, 0L)
        return BackgroundResolver.resolve(t, store.settings(0), if (t > 0) store.settings(t) else null)
    }

    /** Applies the global background to an ImageView placed behind the message list (scaleType centerCrop). */
    fun apply(target: ImageView, theme: Colors.Theme) = apply(target, theme, 0)

    /** Applies the background of [threadId] (0 = global) to an ImageView placed behind the message list. */
    fun apply(target: ImageView, theme: Colors.Theme, threadId: Long) {
        val effective = effective(threadId)
        when (effective.mode) {
            Preferences.CHAT_BG_SOLID -> show(target, ColorDrawable(effective.color))

            Preferences.CHAT_BG_GRADIENT -> {
                val rgb = theme.theme and 0x00FFFFFF
                show(target, GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    intArrayOf((GRADIENT_START_ALPHA shl 24) or rgb, rgb)
                ))
            }

            Preferences.CHAT_BG_IMAGE -> {
                val file = store.imageFile(effective.sourceThreadId)
                if (file.isFile) showImage(target, effective, file) else hide(target)
            }

            else -> hide(target)
        }
    }

    /** Keeps timestamps readable over a busy image: a soft dark shadow, only while the background is an image. */
    fun styleTimestamp(view: TextView) = styleTimestamp(view, 0)

    fun styleTimestamp(view: TextView, threadId: Long) {
        if (effective(threadId).mode == Preferences.CHAT_BG_IMAGE) {
            view.setShadowLayer(4f * view.resources.displayMetrics.density, 0f, 0f, 0xCC000000.toInt())
        } else {
            view.setShadowLayer(0f, 0f, 0f, 0)
        }
    }

    /** Emits whenever a preference that affects the background of [threadId] changes. */
    fun changes(threadId: Long): Observable<Unit> =
        prefs.keyChanges.filter { ChatBackgroundKeys.isRelevant(it, threadId) }.map { Unit }

    fun isNight(context: Context): Boolean {
        val uiMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return DynamicPalette.isNight(
            AppCompatDelegate.getDefaultNightMode(), uiMode == Configuration.UI_MODE_NIGHT_YES)
    }

    /** Bubble fills derived from the image, or null unless the effective mode is Image and Match colours is on. */
    fun matchedBubbles(threadId: Long, context: Context): BubblePair? {
        val effective = effective(threadId)
        if (effective.mode != Preferences.CHAT_BG_IMAGE || !effective.matchColors) return null
        return MatchedColors.forSeed(effective.seed, isNight(context))
    }

    private fun showImage(target: ImageView, effective: EffectiveBackground, file: java.io.File) {
        val metrics = context.resources.displayMetrics
        val (renderW, renderH) = BackgroundCrop.renderSize(metrics.widthPixels, metrics.heightPixels)

        target.visibility = View.VISIBLE
        Glide.with(target)
            .asBitmap()
            .load(file)
            .downsample(DownsampleStrategy.NONE)
            .override(Target.SIZE_ORIGINAL)
            .transform(BackgroundTransformation(
                effective.focusX, effective.focusY, effective.zoom, effective.blur, renderW, renderH))
            .signature(ObjectKey(
                "${effective.imageVersion}:${effective.focusX}:${effective.focusY}:${effective.zoom}" +
                    ":${effective.blur}:$renderW:$renderH"))
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .into(target)

        val percent = AutoDim.totalPercent(effective.dim, effective.luma, effective.autoDim)
        target.setColorFilter(Color.argb(AutoDim.overlayAlpha(percent), 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
    }

    private fun show(target: ImageView, drawable: Drawable) {
        Glide.with(target).clear(target)
        target.clearColorFilter()
        target.setImageDrawable(drawable)
        target.visibility = View.VISIBLE
    }

    private fun hide(target: ImageView) {
        Glide.with(target).clear(target)
        target.clearColorFilter()
        target.setImageDrawable(null)
        target.visibility = View.GONE
    }

}
