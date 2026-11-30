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

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.os.Bundle
import android.net.Uri
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import com.bumptech.glide.Glide
import com.google.android.material.slider.Slider
import com.jakewharton.rxbinding2.view.clicks
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.base.QkController
import dev.octoshrimpy.quik.common.bubble.BubbleColors
import dev.octoshrimpy.quik.common.bubble.BubbleDrawableFactory
import dev.octoshrimpy.quik.common.bubble.BubblePosition
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import dev.octoshrimpy.quik.common.motion.beginStyleTransition
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.common.util.extensions.resolveThemeColor
import dev.octoshrimpy.quik.databinding.ChatBackgroundEditorControllerBinding
import dev.octoshrimpy.quik.feature.chatbackground.AutoDim
import dev.octoshrimpy.quik.feature.chatbackground.BackgroundCrop
import dev.octoshrimpy.quik.feature.chatbackground.BoxBlur
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundImportError
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundRenderer
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundStore
import dev.octoshrimpy.quik.feature.settings.chatstyle.ChatStyleColorDialog
import dev.octoshrimpy.quik.injection.appComponent
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Observable
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.PublishSubject
import java.io.File
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/**
 * The one background editor, for the global background (threadId 0) and for a single chat (threadId > 0).
 * Drags and slider moves only change local values and re-render the preview at most every 16 ms; the value is
 * persisted when the finger lifts.
 */
class ChatBackgroundEditorController(
    args: Bundle
) : QkController<ChatBackgroundEditorControllerBinding, ChatBackgroundEditorView, ChatBackgroundEditorState, ChatBackgroundEditorPresenter>(),
    ChatBackgroundEditorView {

    /** The thread id is stored in the controller args so a re-created controller edits the same chat (never the global one). */
    constructor(threadId: Long) : this(bundleOf(ChatBackgroundEditorLogic.ARG_THREAD_ID to ChatBackgroundEditorLogic.encodeThreadId(threadId)))

    companion object {
        private const val REQUEST_PICK_IMAGE = 3201
        private const val PREVIEW_MARGIN_DP = 144
    }

    @Inject override lateinit var presenter: ChatBackgroundEditorPresenter
    @Inject lateinit var prefs: Preferences
    @Inject lateinit var colors: Colors
    @Inject lateinit var motionPolicy: MotionPolicy
    @Inject lateinit var bubbleFactory: BubbleDrawableFactory
    @Inject lateinit var backgroundRenderer: ChatBackgroundRenderer
    @Inject lateinit var store: ChatBackgroundStore

    override val threadId: Long = ChatBackgroundEditorLogic.decodeThreadId(
        args.containsKey(ChatBackgroundEditorLogic.ARG_THREAD_ID), args.getLong(ChatBackgroundEditorLogic.ARG_THREAD_ID))

    private val modeSelected = PublishSubject.create<Int>()
    private val solidColorSelected = PublishSubject.create<Int>()
    private val imagePicked = PublishSubject.create<Uri>()
    private val imageRemoved = PublishSubject.create<Unit>()
    private val dimCommitted = PublishSubject.create<Int>()
    private val blurCommitted = PublishSubject.create<Int>()
    private val zoomCommitted = PublishSubject.create<Float>()
    private val focusCommitted = PublishSubject.create<Pair<Float, Float>>()
    private val autoDimSelected = PublishSubject.create<Int>()
    private val matchColorsSelected = PublishSubject.create<Int>()
    private val resetToGlobalConfirmed = PublishSubject.create<Unit>()

    /** Emits whenever a local value changed; sampled so the preview re-renders at most every 16 ms. */
    private val renderRequests = PublishSubject.create<Unit>()

    private var state = ChatBackgroundEditorState()
    private var pendingImage: Uri? = null

    // Local values shown by the preview and the sliders; persisted on release, re-synced from state otherwise.
    private var liveDim = 0
    private var liveBlur = 0
    private var liveZoom = Preferences.CHAT_BG_ZOOM_MIN
    private var liveFocusX = 0.5f
    private var liveFocusY = 0.5f
    private var interactions = 0
    private var liveActive = false
    private var imageWidth = 0
    private var imageHeight = 0

    /** The source decoded once at about the preview's size; dim/blur/zoom/pan are drawn from it while the user adjusts. */
    private var previewSource: Bitmap? = null
    private var previewSourceKey: String? = null
    private var liveOut: Bitmap? = null
    private var liveSmall: Bitmap? = null
    private var liveDrawable: BitmapDrawable? = null
    private val livePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private var lastTouchX = 0f
    private var lastTouchY = 0f

    private val viewDisposables = CompositeDisposable()
    private var viewReady = false

    init {
        this.args.putAll(args)
        appComponent.inject(this)
        retainViewMode = RetainViewMode.RETAIN_DETACH
    }

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup): ChatBackgroundEditorControllerBinding =
        ChatBackgroundEditorControllerBinding.inflate(inflater, container, false)

    override fun onViewCreated() {
        viewDisposables.clear()
        viewReady = true

        val metrics = binding.root.resources.displayMetrics
        val (renderW, renderH) = BackgroundCrop.renderSize(metrics.widthPixels, metrics.heightPixels)
        (binding.previewFrame.layoutParams as ConstraintLayout.LayoutParams).dimensionRatio =
            ChatBackgroundEditorLogic.previewRatio(renderW, renderH)

        val isGlobal = threadId == 0L
        binding.resetToGlobal.isVisible = !isGlobal
        // The global opt-ins are switches; a chat has a three-way choice summarised in the row.
        binding.autoDim.widget?.isVisible = isGlobal
        binding.matchColors.widget?.isVisible = isGlobal

        viewDisposables += binding.mode.clicks().subscribe { showModeDialog() }
        viewDisposables += binding.chooseImage.clicks().subscribe { pickImage() }
        viewDisposables += binding.removeImage.clicks().subscribe { imageRemoved.onNext(Unit) }
        viewDisposables += binding.resetPosition.clicks().subscribe { focusCommitted.onNext(0.5f to 0.5f) }
        viewDisposables += binding.autoDim.clicks().subscribe { optInClicked(state.scope.autoDim, autoDimSelected, R.string.comfy_bgeditor_auto_dim_title) }
        viewDisposables += binding.matchColors.clicks().subscribe { optInClicked(state.scope.matchColors, matchColorsSelected, R.string.comfy_bgeditor_match_title) }
        viewDisposables += binding.resetToGlobal.clicks().subscribe { confirmResetToGlobal() }

        bindSlider(binding.dimSlider, { liveDim = it.toInt() }, { dimCommitted.onNext(liveDim) })
        bindSlider(binding.blurSlider, { liveBlur = it.toInt() }, { blurCommitted.onNext(liveBlur) })
        bindSlider(binding.zoomSlider, { liveZoom = ChatBackgroundEditorLogic.percentToZoom(it.toInt()) }, { zoomCommitted.onNext(liveZoom) })

        binding.previewContainer.setOnTouchListener { v, event -> onPreviewTouch(v, event) }

        viewDisposables += renderRequests
            .sample(ChatBackgroundEditorLogic.SLIDER_STEP_MS, TimeUnit.MILLISECONDS, AndroidSchedulers.mainThread())
            .subscribe { renderLive() }

        viewDisposables += colors.themeObservable().skip(1).subscribe { renderSettled() }
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        setTitle(R.string.comfy_chat_bg_title)
        showBackButton(true)
        flushPendingImage()
    }

    override fun onDestroyView(view: View) {
        viewReady = false
        viewDisposables.clear()
        clearPreviewRequest(binding.previewBackground)
        binding.previewBackground.setImageDrawable(null)
        releaseLiveBitmaps()
        previewSourceKey = null
        liveActive = false
        interactions = 0
        imageWidth = 0
        imageHeight = 0
        super.onDestroyView(view)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_PICK_IMAGE || resultCode != Activity.RESULT_OK) return
        pendingImage = ChatBackgroundPicker.contract().parseResult(resultCode, data)
        if (isAttached) flushPendingImage()
    }

    private fun flushPendingImage() {
        pendingImage?.let { uri ->
            pendingImage = null
            imagePicked.onNext(uri)
        }
    }

    override fun render(state: ChatBackgroundEditorState) {
        this.state = state
        val effective = state.effective ?: return
        val rows = state.rows ?: return
        if (!viewReady) return

        val context = binding.root.context
        binding.previewContainer.beginStyleTransition(motionPolicy)

        binding.chooseImage.isVisible = rows.chooseImage
        binding.removeImage.isVisible = rows.removeImage
        binding.dimRow.isVisible = rows.dim
        binding.blurRow.isVisible = rows.blur
        binding.zoomRow.isVisible = rows.zoom
        binding.resetPosition.isVisible = rows.resetPosition
        binding.autoDim.isVisible = rows.autoDim
        binding.matchColors.isVisible = rows.matchColors
        binding.resetToGlobal.isVisible = rows.resetToGlobal

        binding.mode.summary = context.getString(modeLabel(state.scope.mode))

        val isGlobal = threadId == 0L
        if (isGlobal) {
            (binding.autoDim.widget as? CompoundButton)?.isChecked = state.scope.autoDim == Preferences.TRISTATE_ON
            (binding.matchColors.widget as? CompoundButton)?.isChecked = state.scope.matchColors == Preferences.TRISTATE_ON
        } else {
            binding.autoDim.summary = context.getString(tristateLabel(state.scope.autoDim))
            binding.matchColors.summary = context.getString(tristateLabel(state.scope.matchColors))
        }

        if (interactions == 0) {
            liveDim = ChatBackgroundEditorLogic.clampDim(state.scope.dim)
            liveBlur = ChatBackgroundEditorLogic.clampBlur(state.scope.blur)
            liveZoom = state.scope.zoom.coerceIn(Preferences.CHAT_BG_ZOOM_MIN, Preferences.CHAT_BG_ZOOM_MAX)
            liveFocusX = state.scope.focusX.coerceIn(0f, 1f)
            liveFocusY = state.scope.focusY.coerceIn(0f, 1f)
            syncSliders()
        }

        loadPreviewSource(effective.sourceThreadId, rows.dim)
        renderSettled()
    }

    private fun syncSliders() {
        binding.dimSlider.value = liveDim.toFloat()
        binding.blurSlider.value = liveBlur.toFloat()
        binding.zoomSlider.value = ChatBackgroundEditorLogic.zoomToPercent(liveZoom).toFloat()
        updateLabels()
    }

    private fun updateLabels() {
        val context = binding.root.context
        binding.dimLabel.text = context.getString(R.string.comfy_bgeditor_dim_value, liveDim)
        binding.blurLabel.text = context.getString(R.string.comfy_bgeditor_blur_value, liveBlur)
        binding.zoomLabel.text = context.getString(R.string.comfy_bgeditor_zoom_value, ChatBackgroundEditorLogic.zoomToPercent(liveZoom))
    }

    /** The preview's pixel size: the card width and the window aspect, the same for the live bitmap and the decode target. */
    private fun previewPixelSize(): Pair<Int, Int> {
        val metrics = binding.root.resources.displayMetrics
        val (renderW, renderH) = BackgroundCrop.renderSize(metrics.widthPixels, metrics.heightPixels)
        val width = maxOf(1, metrics.widthPixels - (PREVIEW_MARGIN_DP * metrics.density).toInt())
        return width to maxOf(1, (width.toLong() * renderH / renderW).toInt())
    }

    /** Decodes the image once (off the main thread) at about the preview's size; replaced only when the image changes. */
    private fun loadPreviewSource(sourceThreadId: Long, imageScope: Boolean) {
        if (!imageScope) return
        val file = store.imageFile(sourceThreadId)
        val key = "${file.name}:${state.scope.imageVersion}"
        if (key == previewSourceKey) return
        previewSourceKey = key
        val (previewW, previewH) = previewPixelSize()
        viewDisposables += Observable.fromCallable { decodeForPreview(file, maxOf(previewW, previewH)) }
            .subscribeOn(Schedulers.io())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ decoded ->
                if (!viewReady || key != previewSourceKey) {
                    decoded.bitmap.recycle()
                    return@subscribe
                }
                previewSource?.recycle()
                previewSource = decoded.bitmap
                imageWidth = decoded.width
                imageHeight = decoded.height
            }, {
                previewSource = null
                imageWidth = 0
                imageHeight = 0
            })
    }

    private class DecodedPreview(val bitmap: Bitmap, val width: Int, val height: Int)

    private fun decodeForPreview(file: File, targetLongEdge: Int): DecodedPreview {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        val width = bounds.outWidth
        val height = bounds.outHeight
        require(width > 0 && height > 0) { "unreadable background" }
        val options = BitmapFactory.Options().apply {
            inSampleSize = ChatBackgroundEditorLogic.previewSampleSize(width, height, targetLongEdge)
        }
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.path, options)) { "unreadable background" }
        return DecodedPreview(bitmap, width, height)
    }

    /**
     * Cancels the Glide request on [target]. Uses the application context: Glide.with(view or activity) throws
     * "You cannot start a load for a destroyed activity" when the activity is already gone (rotation, night mode).
     */
    private fun clearPreviewRequest(target: View) {
        Glide.with(target.context.applicationContext).clear(target)
    }

    private fun releaseLiveBitmaps() {
        previewSource?.recycle()
        previewSource = null
        liveDrawable = null
        liveOut?.recycle()
        liveOut = null
        liveSmall?.recycle()
        liveSmall = null
    }

    /** Draws the preview from the persisted settings: exactly what the chat shows. */
    private fun renderSettled() {
        if (!viewReady) return
        liveActive = false
        val theme = colors.theme()
        val context = binding.root.context
        val isRtl = binding.root.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val style = prefs.bubbleStyle.get()

        val matched = backgroundRenderer.matchedBubbles(threadId, context)
        val incomingFill = matched?.incoming ?: BubbleColors.incoming(prefs.bubbleInColor.get(), null, theme.theme)
        val outgoingFill = matched?.outgoing
            ?: BubbleColors.outgoing(prefs.bubbleOutColor.get(), context.resolveThemeColor(R.attr.bubbleColor))

        binding.previewIncoming.background = bubbleFactory.create(style, BubblePosition.ONLY, false, incomingFill, isRtl)
        binding.previewIncoming.setTextColor(BubbleColors.textColor(incomingFill))
        binding.previewOutgoing.background = bubbleFactory.create(style, BubblePosition.ONLY, true, outgoingFill, isRtl)
        binding.previewOutgoing.setTextColor(BubbleColors.textColor(outgoingFill))

        backgroundRenderer.apply(binding.previewBackground, theme, threadId)
    }

    /**
     * Draws the preview from the local (not yet persisted) values, from the once-decoded preview-sized source: crop,
     * optional blur (1/4 scale box blur, radius scaled to the preview size) and the dim overlay. No decode per tick.
     */
    private fun renderLive() {
        if (!viewReady) return
        val effective = state.effective ?: return
        val source = previewSource ?: return
        if (effective.mode != Preferences.CHAT_BG_IMAGE || source.isRecycled) return

        val preview = binding.previewBackground
        val (outW, outH) = previewPixelSize()
        val out = liveOut ?: Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888).also { liveOut = it }
        val crop = BackgroundCrop.sourceRect(source.width, source.height, out.width, out.height, liveFocusX, liveFocusY, liveZoom)
        val canvas = Canvas(out)
        canvas.drawBitmap(source, Rect(crop.left, crop.top, crop.right, crop.bottom), Rect(0, 0, out.width, out.height), livePaint)

        if (liveBlur > 0) {
            val smallW = maxOf(1, out.width / 4)
            val smallH = maxOf(1, out.height / 4)
            val small = liveSmall ?: Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888).also { liveSmall = it }
            Canvas(small).drawBitmap(out, null, Rect(0, 0, small.width, small.height), livePaint)
            val pixels = IntArray(small.width * small.height)
            small.getPixels(pixels, 0, small.width, 0, 0, small.width, small.height)
            val radius = ChatBackgroundEditorLogic.previewBlurRadius(liveBlur, maxOf(out.width, out.height))
            small.setPixels(BoxBlur.blur(pixels, small.width, small.height, radius), 0, small.width, 0, 0, small.width, small.height)
            canvas.drawBitmap(small, null, Rect(0, 0, out.width, out.height), livePaint)
        }

        if (!liveActive) {
            liveActive = true
            clearPreviewRequest(preview)
            val drawable = liveDrawable ?: BitmapDrawable(preview.resources, out).also { liveDrawable = it }
            preview.setImageDrawable(drawable)
            preview.visibility = View.VISIBLE
        }
        liveDrawable?.invalidateSelf()
        val percent = AutoDim.totalPercent(liveDim, effective.luma, effective.autoDim)
        preview.setColorFilter(Color.argb(AutoDim.overlayAlpha(percent), 0, 0, 0), PorterDuff.Mode.SRC_ATOP)
    }

    private fun bindSlider(slider: Slider, onValue: (Float) -> Unit, onCommit: () -> Unit) {
        var touching = false
        slider.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(slider: Slider) {
                touching = true
                interactions++
            }

            override fun onStopTrackingTouch(slider: Slider) {
                touching = false
                onCommit()
                interactions--
            }
        })
        slider.addOnChangeListener { _, value, fromUser ->
            if (!fromUser) return@addOnChangeListener
            onValue(value)
            updateLabels()
            renderRequests.onNext(Unit)
            // accessibility actions and key presses change the value without a touch gesture
            if (!touching) onCommit()
        }
    }

    private fun onPreviewTouch(view: View, event: MotionEvent): Boolean {
        val panning = state.rows?.resetPosition == true && imageWidth > 0 && imageHeight > 0
        if (!panning) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastTouchX = event.x
                lastTouchY = event.y
                interactions++
                view.parent?.requestDisallowInterceptTouchEvent(true)
            }

            MotionEvent.ACTION_MOVE -> {
                val (x, y) = BackgroundCrop.panFocus(
                    liveFocusX, liveFocusY, event.x - lastTouchX, event.y - lastTouchY,
                    imageWidth, imageHeight, view.width, view.height, liveZoom)
                liveFocusX = x
                liveFocusY = y
                lastTouchX = event.x
                lastTouchY = event.y
                renderRequests.onNext(Unit)
            }

            MotionEvent.ACTION_UP -> {
                interactions--
                focusCommitted.onNext(liveFocusX to liveFocusY)
                view.performClick()
            }

            MotionEvent.ACTION_CANCEL -> {
                interactions--
                render(state)
            }

            else -> return false
        }
        return true
    }

    override fun modeSelected(): Observable<Int> = modeSelected
    override fun solidColorSelected(): Observable<Int> = solidColorSelected
    override fun imagePicked(): Observable<Uri> = imagePicked
    override fun imageRemoved(): Observable<Unit> = imageRemoved
    override fun dimCommitted(): Observable<Int> = dimCommitted
    override fun blurCommitted(): Observable<Int> = blurCommitted
    override fun zoomCommitted(): Observable<Float> = zoomCommitted
    override fun focusCommitted(): Observable<Pair<Float, Float>> = focusCommitted
    override fun autoDimSelected(): Observable<Int> = autoDimSelected
    override fun matchColorsSelected(): Observable<Int> = matchColorsSelected
    override fun resetToGlobalConfirmed(): Observable<Unit> = resetToGlobalConfirmed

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

    private fun modeLabel(mode: Int): Int = when (mode) {
        Preferences.CHAT_BG_INHERIT -> R.string.comfy_bgeditor_mode_use_global
        Preferences.CHAT_BG_SOLID -> R.string.comfy_chat_bg_solid
        Preferences.CHAT_BG_GRADIENT -> R.string.comfy_chat_bg_gradient
        Preferences.CHAT_BG_IMAGE -> R.string.comfy_chat_bg_image
        else -> R.string.comfy_chat_bg_none
    }

    private fun tristateLabel(value: Int): Int = when (value) {
        Preferences.TRISTATE_ON -> R.string.comfy_bgeditor_tristate_on
        Preferences.TRISTATE_OFF -> R.string.comfy_bgeditor_tristate_off
        else -> R.string.comfy_bgeditor_tristate_inherit
    }

    private fun showModeDialog() {
        val activity = activity ?: return
        val modes = ChatBackgroundEditorLogic.modeOptions(threadId)
        AlertDialog.Builder(activity)
            .setTitle(R.string.comfy_bgeditor_mode_title)
            .setItems(modes.map { activity.getString(modeLabel(it)) }.toTypedArray()) { _, which ->
                when (val mode = modes[which]) {
                    Preferences.CHAT_BG_SOLID -> ChatStyleColorDialog.show(
                        activity, R.string.comfy_chat_bg_solid, ChatStyleColorDialog.backgroundPalette(colors),
                        state.scope.color, false) { color -> confirmDroppingImage(mode) { solidColorSelected.onNext(color) } }
                    Preferences.CHAT_BG_IMAGE -> pickImage()
                    else -> confirmDroppingImage(mode) { modeSelected.onNext(mode) }
                }
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Leaving Image mode deletes the stored image, so ask first when this scope has one. */
    private fun confirmDroppingImage(newMode: Int, proceed: () -> Unit) {
        val activity = activity
        if (activity == null || !ChatBackgroundEditorLogic.needsDropConfirmation(state.scope.mode, newMode)) {
            proceed()
            return
        }
        AlertDialog.Builder(activity)
            .setTitle(R.string.comfy_bgeditor_drop_image_title)
            .setMessage(R.string.comfy_bgeditor_drop_image_message)
            .setPositiveButton(R.string.comfy_bgeditor_drop_image_confirm) { _, _ -> proceed() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    /** Global scope: a switch. Chat scope: Same as global / Off / On. */
    private fun optInClicked(current: Int, target: PublishSubject<Int>, @StringRes title: Int) {
        if (threadId == 0L) {
            target.onNext(ChatBackgroundEditorLogic.globalTristate(current != Preferences.TRISTATE_ON))
            return
        }
        val activity = activity ?: return
        val options = ChatBackgroundEditorLogic.tristateOptions()
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setSingleChoiceItems(options.map { activity.getString(tristateLabel(it)) }.toTypedArray(), options.indexOf(current)) { dialog, which ->
                dialog.dismiss()
                target.onNext(options[which])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun confirmResetToGlobal() {
        val activity = activity ?: return
        AlertDialog.Builder(activity)
            .setTitle(R.string.comfy_bgeditor_reset_global)
            .setMessage(R.string.comfy_bgeditor_reset_global_message)
            .setPositiveButton(R.string.comfy_bgeditor_reset_confirm) { _, _ -> resetToGlobalConfirmed.onNext(Unit) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pickImage() {
        val activity = activity ?: return
        val intent = ChatBackgroundPicker.contract().createIntent(activity, ChatBackgroundPicker.request())
        try {
            startActivityForResult(intent, REQUEST_PICK_IMAGE)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(activity, R.string.comfy_chat_bg_no_picker, Toast.LENGTH_LONG).show()
        }
    }

}
