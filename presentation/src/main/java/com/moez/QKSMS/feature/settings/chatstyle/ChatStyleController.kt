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
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.view.isVisible
import com.f2prateek.rx.preferences2.Preference
import com.jakewharton.rxbinding2.view.clicks
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.base.QkController
import dev.octoshrimpy.quik.common.bubble.BubbleColors
import dev.octoshrimpy.quik.common.bubble.BubbleDrawableFactory
import dev.octoshrimpy.quik.common.bubble.BubblePosition
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import dev.octoshrimpy.quik.common.motion.beginStyleTransition
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.common.util.extensions.dpToPx
import dev.octoshrimpy.quik.common.util.extensions.resolveThemeColor
import dev.octoshrimpy.quik.databinding.ChatStyleControllerBinding
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundImportError
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundRenderer
import dev.octoshrimpy.quik.injection.appComponent
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Observable
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.subjects.PublishSubject
import javax.inject.Inject

class ChatStyleController : QkController<ChatStyleControllerBinding, ChatStyleView, ChatStyleState, ChatStylePresenter>(), ChatStyleView {

    companion object {
        private const val REQUEST_PICK_IMAGE = 3101
        private val BUBBLE_SHADES = listOf(3, 5, 8)
        private val BACKGROUND_SHADES = listOf(0, 2, 8, 9)
    }

    @Inject override lateinit var presenter: ChatStylePresenter
    @Inject lateinit var prefs: Preferences
    @Inject lateinit var colors: Colors
    @Inject lateinit var motionPolicy: MotionPolicy
    @Inject lateinit var bubbleFactory: BubbleDrawableFactory
    @Inject lateinit var backgroundRenderer: ChatBackgroundRenderer

    private val bubbleStyleSelected = PublishSubject.create<Int>()
    private val incomingColorSelected = PublishSubject.create<Int>()
    private val outgoingColorSelected = PublishSubject.create<Int>()
    private val backgroundModeSelected = PublishSubject.create<Int>()
    private val backgroundColorSelected = PublishSubject.create<Int>()
    private val imagePicked = PublishSubject.create<Uri>()
    private val imageRemoved = PublishSubject.create<Unit>()
    private val timestampModeSelected = PublishSubject.create<Int>()
    private val avatarsInChatToggled = PublishSubject.create<Boolean>()

    private var hasImage = false
    private var pendingImage: Uri? = null
    private var syncingRadios = false
    private var incomingRevealed = false
    private var outgoingRevealed = false

    /** Everything bound to the current view; cleared when the view is destroyed so a released binding is never used. */
    private val viewDisposables = CompositeDisposable()
    /** True between onViewCreated and onDestroyView; Controller.view is still null while onViewCreated runs. */
    private var viewReady = false

    init {
        appComponent.inject(this)
        retainViewMode = RetainViewMode.RETAIN_DETACH
    }

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup): ChatStyleControllerBinding =
        ChatStyleControllerBinding.inflate(inflater, container, false)

    override fun onViewCreated() {
        viewDisposables.clear()
        viewReady = true
        binding.bubbleStyleGroup.setOnCheckedChangeListener { _, checkedId ->
            if (syncingRadios) return@setOnCheckedChangeListener
            styleForRadio(checkedId)?.let(bubbleStyleSelected::onNext)
        }

        viewDisposables += binding.incomingColor.clicks()
            .subscribe {
                showPalette(R.string.comfy_bubble_color_incoming, BUBBLE_SHADES, prefs.bubbleInColor.get(), true,
                    incomingColorSelected::onNext)
            }
        viewDisposables += binding.outgoingColor.clicks()
            .subscribe {
                showPalette(R.string.comfy_bubble_color_outgoing, BUBBLE_SHADES, prefs.bubbleOutColor.get(), true,
                    outgoingColorSelected::onNext)
            }
        viewDisposables += binding.background.clicks()
            .subscribe { showBackgroundDialog() }
        viewDisposables += binding.timestamps.clicks()
            .subscribe { showTimestampDialog() }
        viewDisposables += binding.avatarsInChat.clicks()
            .map { !prefs.avatarsInChat.get() }
            .subscribe(avatarsInChatToggled::onNext)

        binding.previewIncoming.setOnClickListener { revealTimestamp(incoming = true) }
        binding.previewOutgoing.setOnClickListener { revealTimestamp(incoming = false) }

        // Observed on the main thread: the preview re-binds synchronously in the emission callback.
        val watched = listOf<Preference<*>>(
            prefs.bubbleStyle, prefs.bubbleInColor, prefs.bubbleOutColor, prefs.chatBackground,
            prefs.chatBackgroundColor, prefs.chatBackgroundImageVersion, prefs.timestampMode,
            prefs.avatarsInChat, prefs.avatarShape)
        viewDisposables += Observable.merge(watched.map { pref -> pref.asObservable().skip(1).map { Unit } })
            .mergeWith(colors.themeObservable().skip(1).map { Unit })
            .subscribe {
                binding.previewContainer.beginStyleTransition(motionPolicy)
                render()
            }

        render()
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        // Presenter subscriptions are scoped to this attach (ended by the lifecycle on detach), so bind on every attach.
        presenter.bindIntents(this)
        setTitle(R.string.comfy_chat_style_title)
        showBackButton(true)
        flushPendingImage()
    }

    override fun onDestroyView(view: View) {
        viewReady = false
        viewDisposables.clear()
        super.onDestroyView(view)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_PICK_IMAGE || resultCode != Activity.RESULT_OK) return
        pendingImage = data?.data
        if (isAttached) flushPendingImage()
    }

    private fun flushPendingImage() {
        pendingImage?.let { uri ->
            pendingImage = null
            imagePicked.onNext(uri)
        }
    }

    override fun render(state: ChatStyleState) {
        hasImage = state.hasImage
    }

    override fun bubbleStyleSelected(): Observable<Int> = bubbleStyleSelected
    override fun incomingColorSelected(): Observable<Int> = incomingColorSelected
    override fun outgoingColorSelected(): Observable<Int> = outgoingColorSelected
    override fun backgroundModeSelected(): Observable<Int> = backgroundModeSelected
    override fun backgroundColorSelected(): Observable<Int> = backgroundColorSelected
    override fun imagePicked(): Observable<Uri> = imagePicked
    override fun imageRemoved(): Observable<Unit> = imageRemoved
    override fun timestampModeSelected(): Observable<Int> = timestampModeSelected
    override fun avatarsInChatToggled(): Observable<Boolean> = avatarsInChatToggled

    override fun showImportError(error: ChatBackgroundImportError) {
        val message = when (error) {
            ChatBackgroundImportError.UNSAFE_URI -> R.string.comfy_chat_bg_error_unsafe_uri
            ChatBackgroundImportError.TOO_LARGE -> R.string.comfy_chat_bg_error_too_large
            ChatBackgroundImportError.UNREADABLE -> R.string.comfy_chat_bg_error_unreadable
            ChatBackgroundImportError.BAD_DIMENSIONS -> R.string.comfy_chat_bg_error_bad_dimensions
            ChatBackgroundImportError.IO -> R.string.comfy_chat_bg_error_io
        }
        activity?.let { Toast.makeText(it, message, Toast.LENGTH_LONG).show() }
    }

    /** Re-binds the preview card and the setting rows from the current preferences. */
    private fun render() {
        if (!viewReady) return
        val theme = colors.theme()
        val context = binding.root.context
        val isRtl = binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val style = prefs.bubbleStyle.get()

        val incomingFill = BubbleColors.incoming(prefs.bubbleInColor.get(), null, theme.theme)
        val outgoingFill = BubbleColors.outgoing(prefs.bubbleOutColor.get(), context.resolveThemeColor(R.attr.bubbleColor))

        binding.previewIncoming.background = bubbleFactory.create(style, BubblePosition.ONLY, false, incomingFill, isRtl)
        binding.previewIncoming.setTextColor(BubbleColors.textColor(incomingFill))
        binding.previewOutgoing.background = bubbleFactory.create(style, BubblePosition.ONLY, true, outgoingFill, isRtl)
        binding.previewOutgoing.setTextColor(BubbleColors.textColor(outgoingFill))

        backgroundRenderer.apply(binding.previewBackground, theme)

        binding.previewAvatar.isVisible = prefs.avatarsInChat.get()
        binding.previewAvatar.background = GradientDrawable().apply {
            setColor(theme.theme)
            if (prefs.avatarShape.get() == Preferences.AVATAR_SHAPE_ROUNDED_SQUARE) {
                cornerRadius = 12f * context.resources.displayMetrics.density
            } else {
                shape = GradientDrawable.OVAL
            }
        }
        binding.previewAvatar.setColorFilter(theme.textPrimary)

        backgroundRenderer.styleTimestamp(binding.previewTimeIncoming)
        backgroundRenderer.styleTimestamp(binding.previewTimeOutgoing)

        val timestamps = prefs.timestampMode.get()
        binding.previewTimeIncoming.isVisible = when (timestamps) {
            Preferences.TIMESTAMP_ALWAYS, Preferences.TIMESTAMP_GROUPED -> true
            else -> incomingRevealed && timestamps == Preferences.TIMESTAMP_TAP
        }
        binding.previewTimeOutgoing.isVisible = when (timestamps) {
            Preferences.TIMESTAMP_ALWAYS -> true
            Preferences.TIMESTAMP_TAP -> outgoingRevealed
            else -> false
        }

        syncingRadios = true
        binding.bubbleStyleGroup.check(radioForStyle(style))
        syncingRadios = false

        binding.incomingColor.widget?.backgroundTintList = android.content.res.ColorStateList.valueOf(incomingFill)
        binding.incomingColor.summary = colorSummary(prefs.bubbleInColor.get())
        binding.outgoingColor.widget?.backgroundTintList = android.content.res.ColorStateList.valueOf(outgoingFill)
        binding.outgoingColor.summary = colorSummary(prefs.bubbleOutColor.get())

        binding.background.summary = context.getString(when (prefs.chatBackground.get()) {
            Preferences.CHAT_BG_SOLID -> R.string.comfy_chat_bg_solid
            Preferences.CHAT_BG_GRADIENT -> R.string.comfy_chat_bg_gradient
            Preferences.CHAT_BG_IMAGE -> R.string.comfy_chat_bg_image
            else -> R.string.comfy_chat_bg_none
        })
        binding.timestamps.summary = context.getString(timestampLabel(timestamps))
        (binding.avatarsInChat.widget as? CompoundButton)?.isChecked = prefs.avatarsInChat.get()
    }

    private fun colorSummary(pref: Int): String = binding.root.context.getString(
        if (pref == Preferences.COLOR_AUTO) R.string.comfy_bubble_color_auto else R.string.comfy_bubble_color_custom)

    private fun revealTimestamp(incoming: Boolean) {
        if (prefs.timestampMode.get() != Preferences.TIMESTAMP_TAP) return
        if (incoming) incomingRevealed = !incomingRevealed else outgoingRevealed = !outgoingRevealed
        binding.previewContainer.beginStyleTransition(motionPolicy)
        render()
    }

    private fun styleForRadio(id: Int): Int? = when (id) {
        R.id.styleRounded -> Preferences.BUBBLE_STYLE_ROUNDED
        R.id.styleModern -> Preferences.BUBBLE_STYLE_MODERN
        R.id.styleSquare -> Preferences.BUBBLE_STYLE_SQUARE
        R.id.stylePill -> Preferences.BUBBLE_STYLE_PILL
        else -> null
    }

    private fun radioForStyle(style: Int): Int = when (style) {
        Preferences.BUBBLE_STYLE_MODERN -> R.id.styleModern
        Preferences.BUBBLE_STYLE_SQUARE -> R.id.styleSquare
        Preferences.BUBBLE_STYLE_PILL -> R.id.stylePill
        else -> R.id.styleRounded
    }

    private fun timestampLabel(mode: Int): Int = when (mode) {
        Preferences.TIMESTAMP_ALWAYS -> R.string.comfy_chat_timestamps_always
        Preferences.TIMESTAMP_TAP -> R.string.comfy_chat_timestamps_tap
        else -> R.string.comfy_chat_timestamps_grouped
    }

    private fun showPalette(title: Int, shades: List<Int>, selected: Int, showAuto: Boolean, onSelected: (Int) -> Unit) {
        val activity = activity ?: return
        val palette = shades.flatMap { shade -> colors.materialColors.map { hue -> hue[shade] } }
        ChatStyleColorDialog.show(activity, title, palette, selected, showAuto, onSelected)
    }

    private fun showTimestampDialog() {
        val activity = activity ?: return
        val modes = listOf(Preferences.TIMESTAMP_GROUPED, Preferences.TIMESTAMP_ALWAYS, Preferences.TIMESTAMP_TAP)
        val labels = modes.map { activity.getString(timestampLabel(it)) }.toTypedArray()
        AlertDialog.Builder(activity)
            .setTitle(R.string.comfy_chat_timestamps_title)
            .setSingleChoiceItems(labels, modes.indexOf(prefs.timestampMode.get())) { dialog, which ->
                dialog.dismiss()
                timestampModeSelected.onNext(modes[which])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showBackgroundDialog() {
        val activity = activity ?: return
        val entries = mutableListOf(
            R.string.comfy_chat_bg_none, R.string.comfy_chat_bg_solid,
            R.string.comfy_chat_bg_gradient, R.string.comfy_chat_bg_image)
        if (hasImage) entries += R.string.comfy_chat_bg_remove_image

        AlertDialog.Builder(activity)
            .setTitle(R.string.comfy_chat_bg_title)
            .setItems(entries.map(activity::getString).toTypedArray()) { _, which ->
                when (entries[which]) {
                    R.string.comfy_chat_bg_none -> backgroundModeSelected.onNext(Preferences.CHAT_BG_NONE)
                    R.string.comfy_chat_bg_gradient -> backgroundModeSelected.onNext(Preferences.CHAT_BG_GRADIENT)
                    R.string.comfy_chat_bg_solid -> showPalette(R.string.comfy_chat_bg_solid, BACKGROUND_SHADES,
                        prefs.chatBackgroundColor.get(), false, backgroundColorSelected::onNext)
                    R.string.comfy_chat_bg_image -> pickImage()
                    R.string.comfy_chat_bg_remove_image -> imageRemoved.onNext(Unit)
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pickImage() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT)
            .addCategory(Intent.CATEGORY_OPENABLE)
            .setType("image/*")
        try {
            startActivityForResult(intent, REQUEST_PICK_IMAGE)
        } catch (e: ActivityNotFoundException) {
            activity?.let { Toast.makeText(it, R.string.comfy_chat_bg_no_picker, Toast.LENGTH_LONG).show() }
        }
    }

}
