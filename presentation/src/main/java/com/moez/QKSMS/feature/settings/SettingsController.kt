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
package dev.octoshrimpy.quik.feature.settings

import android.animation.ObjectAnimator
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Typeface
import android.os.Build
import android.text.format.DateFormat
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.bluelinelabs.conductor.RouterTransaction
import com.google.android.material.snackbar.Snackbar
import com.jakewharton.rxbinding2.view.clicks
import com.jakewharton.rxbinding2.view.longClicks
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dev.octoshrimpy.quik.BuildConfig
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.MenuItem
import dev.octoshrimpy.quik.common.QkChangeHandler
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import dev.octoshrimpy.quik.common.QkDialog
import dev.octoshrimpy.quik.common.base.QkController
import dev.octoshrimpy.quik.common.motion.beginStyleTransition
import dev.octoshrimpy.quik.common.theme.FontFamilies
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.common.util.FontProvider
import dev.octoshrimpy.quik.common.util.TextViewStyler
import dev.octoshrimpy.quik.common.util.extensions.animateLayoutChanges
import dev.octoshrimpy.quik.common.util.extensions.setBackgroundTint
import dev.octoshrimpy.quik.common.util.extensions.setVisible
import dev.octoshrimpy.quik.common.widget.PreferenceView
import dev.octoshrimpy.quik.common.widget.TextInputDialog
import dev.octoshrimpy.quik.databinding.SettingsControllerBinding
import dev.octoshrimpy.quik.feature.settings.about.AboutController
import dev.octoshrimpy.quik.feature.settings.chatstyle.ChatStyleController
import dev.octoshrimpy.quik.feature.settings.swipe.SwipeActionsController
import dev.octoshrimpy.quik.feature.themepicker.ThemePickerController
import dev.octoshrimpy.quik.injection.appComponent
import dev.octoshrimpy.quik.repository.SyncRepository
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Observable
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import javax.inject.Inject

class SettingsController : QkController<SettingsControllerBinding, SettingsView, SettingsState, SettingsPresenter>(), SettingsView {

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup): SettingsControllerBinding =
        SettingsControllerBinding.inflate(inflater, container, false)

    @Inject lateinit var context: Context
    @Inject lateinit var colors: Colors
    @Inject lateinit var nightModeDialog: QkDialog
    @Inject lateinit var textSizeDialog: QkDialog
    @Inject lateinit var sendDelayDialog: QkDialog
    @Inject lateinit var mmsSizeDialog: QkDialog
    @Inject lateinit var messageLinkHandlingDialog: QkDialog
    @Inject lateinit var themeSourceDialog: QkDialog
    @Inject lateinit var fontFamilyDialog: QkDialog
    @Inject lateinit var avatarShapeDialog: QkDialog
    @Inject lateinit var enterBehaviorDialog: QkDialog
    @Inject lateinit var motionPolicy: MotionPolicy
    @Inject lateinit var prefs: Preferences
    @Inject lateinit var textViewStyler: TextViewStyler
    @Inject lateinit var fontProvider: FontProvider

    @Inject override lateinit var presenter: SettingsPresenter

    private val signatureDialog: TextInputDialog by lazy {
        TextInputDialog(activity!!, context.getString(R.string.settings_signature_title), signatureSubject::onNext)
    }

    private val startTimeSelectedSubject: Subject<Pair<Int, Int>> = PublishSubject.create()
    private val endTimeSelectedSubject: Subject<Pair<Int, Int>> = PublishSubject.create()
    private val signatureSubject: Subject<String> = PublishSubject.create()

    private val progressAnimator by lazy { ObjectAnimator.ofInt(binding.syncingProgress, "progress", 0, 0) }

    init {
        appComponent.inject(this)
        retainViewMode = RetainViewMode.RETAIN_DETACH

        colors.themeObservable()
                .autoDisposable(scope())
                .subscribe { activity?.recreate() }
    }

    override fun onViewCreated() {
        if (motionPolicy.enabled()) {
            binding.preferences.postDelayed({ binding.preferences.animateLayoutChanges = true }, 100)
        }

        when (Build.VERSION.SDK_INT >= 29) {
            true -> nightModeDialog.adapter.setData(R.array.night_modes)
            false -> nightModeDialog.adapter.data = context.resources.getStringArray(R.array.night_modes)
                    .mapIndexed { index, title -> MenuItem(title, index) }
                    .drop(1)
        }
        textSizeDialog.adapter.setData(R.array.text_sizes)
        sendDelayDialog.adapter.setData(R.array.delayed_sending_labels)
        mmsSizeDialog.adapter.setData(R.array.mms_sizes, R.array.mms_sizes_ids)
        messageLinkHandlingDialog.adapter.setData(R.array.messageLinkHandlings, R.array.messageLinkHandling_ids)
        themeSourceDialog.adapter.setData(R.array.comfy_theme_sources)
        fontFamilyDialog.adapter.setData(R.array.comfy_font_families)
        avatarShapeDialog.adapter.setData(R.array.comfy_avatar_shapes)
        enterBehaviorDialog.adapter.setData(R.array.comfy_enter_behaviors)

        Observable.merge(prefs.fontFamily.asObservable().map { }, prefs.textSize.asObservable().map { })
                .autoDisposable(scope())
                .subscribe { rebindFontSamples() }

        binding.themeSource.setVisible(SettingsPolicy.themeSourceRowVisible(Build.VERSION.SDK_INT))

        binding.about.summary = context.getString(R.string.settings_version, BuildConfig.VERSION_NAME)
    }

    /** Styles both sample lines from the current fontFamily and textSize, the same way TextViewStyler does for every
     *  QkTextView. Runs synchronously in the preference callbacks; the activity recreate that follows is unchanged. */
    private fun rebindFontSamples() {
        val samples = listOf(binding.fontPreviewFamily, binding.fontPreviewSize)
        binding.preferences.beginStyleTransition(motionPolicy)
        val systemFamily = FontFamilies.systemFamilyName(prefs.fontFamily.get())
        samples.forEach { sample ->
            val style = sample.typeface?.style ?: Typeface.NORMAL
            if (systemFamily == null) {
                fontProvider.getLato { lato -> sample.setTypeface(lato, style) }
            } else {
                sample.setTypeface(Typeface.create(systemFamily, Typeface.NORMAL), style)
            }
            textViewStyler.setTextSize(sample, TextViewStyler.SIZE_PRIMARY)
        }
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        setTitle(R.string.title_settings)
        showBackButton(true)
    }

    override fun preferenceClicks(): Observable<PreferenceView> = (0 until binding.preferences.childCount)
            .map { index -> binding.preferences.getChildAt(index) }
            .mapNotNull { view -> view as? PreferenceView }
            .map { preference -> preference.clicks().map { preference } }
            .let { preferences -> Observable.merge(preferences) }

    override fun aboutLongClicks(): Observable<*> = binding.about.longClicks()

    override fun themeSourceSelected(): Observable<Int> = themeSourceDialog.adapter.menuItemClicks

    override fun fontFamilySelected(): Observable<Int> = fontFamilyDialog.adapter.menuItemClicks

    override fun avatarShapeSelected(): Observable<Int> = avatarShapeDialog.adapter.menuItemClicks

    override fun enterBehaviorSelected(): Observable<Int> = enterBehaviorDialog.adapter.menuItemClicks

    override fun nightModeSelected(): Observable<Int> = nightModeDialog.adapter.menuItemClicks

    override fun nightStartSelected(): Observable<Pair<Int, Int>> = startTimeSelectedSubject

    override fun nightEndSelected(): Observable<Pair<Int, Int>> = endTimeSelectedSubject

    override fun textSizeSelected(): Observable<Int> = textSizeDialog.adapter.menuItemClicks

    override fun sendDelaySelected(): Observable<Int> = sendDelayDialog.adapter.menuItemClicks

    override fun signatureChanged(): Observable<String> = signatureSubject

    override fun mmsSizeSelected(): Observable<Int> = mmsSizeDialog.adapter.menuItemClicks

    override fun messageLinkHandlingSelected(): Observable<Int> = messageLinkHandlingDialog.adapter.menuItemClicks

    override fun render(state: SettingsState) {
        binding.theme.findViewById<View>(R.id.themePreview)?.setBackgroundTint(state.theme)
        binding.night.summary = state.nightModeSummary
        nightModeDialog.adapter.selectedItem = state.nightModeId
        binding.nightStart.setVisible(state.nightModeId == Preferences.NIGHT_MODE_AUTO)
        binding.nightStart.summary = state.nightStart
        binding.nightEnd.setVisible(state.nightModeId == Preferences.NIGHT_MODE_AUTO)
        binding.nightEnd.summary = state.nightEnd

        binding.black.setVisible(state.nightModeId != Preferences.NIGHT_MODE_OFF)
        binding.black.checkbox?.isChecked = state.black

        binding.autoEmoji.checkbox?.isChecked = state.autoEmojiEnabled

        binding.delayed.summary = state.sendDelaySummary
        sendDelayDialog.adapter.selectedItem = state.sendDelayId

        binding.delivery.checkbox?.isChecked = state.deliveryEnabled
        binding.reactions.checkbox?.isChecked = state.reactionsEnabled

        binding.unreadAtTop.checkbox?.isChecked = state.unreadAtTopEnabled

        binding.signature.summary = state.signature.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.settings_signature_summary)

        binding.textSize.summary = state.textSizeSummary
        textSizeDialog.adapter.selectedItem = state.textSizeId

        binding.autoColor.checkbox?.isChecked = state.autoColor

        binding.themeSource.summary = state.themeSourceSummary
        themeSourceDialog.adapter.selectedItem = state.themeSourceId

        binding.fontFamily.summary = state.fontFamilySummary
        fontFamilyDialog.adapter.selectedItem = state.fontFamilyId

        binding.avatarsInList.checkbox?.isChecked = state.avatarsInList

        binding.avatarShape.summary = state.avatarShapeSummary
        avatarShapeDialog.adapter.selectedItem = state.avatarShapeId

        binding.enterBehavior.summary = state.enterBehaviorSummary
        enterBehaviorDialog.adapter.selectedItem = state.enterBehaviorId

        binding.animations.checkbox?.isChecked = state.animationsEnabled

        binding.showStt.checkbox?.isChecked = state.showStt

        binding.unicode.checkbox?.isChecked = state.stripUnicodeEnabled
        binding.mobileOnly.checkbox?.isChecked = state.mobileOnly

        binding.longAsMms.checkbox?.isChecked = state.longAsMms

        binding.mmsSize.summary = state.maxMmsSizeSummary
        mmsSizeDialog.adapter.selectedItem = state.maxMmsSizeId

        binding.messsageLinkHandling.summary = state.messageLinkHandlingSummary
        messageLinkHandlingDialog.adapter.selectedItem = state.messageLinkHandlingId

        binding.disableScreenshots.checkbox?.isChecked = state.disableScreenshotsEnabled

        when (state.syncProgress) {
            is SyncRepository.SyncProgress.Idle -> binding.syncingProgress.isVisible = false

            is SyncRepository.SyncProgress.Running -> {
                binding.syncingProgress.isVisible = true
                binding.syncingProgress.max = state.syncProgress.max
                progressAnimator.apply { setIntValues(binding.syncingProgress.progress, state.syncProgress.progress) }.start()
                binding.syncingProgress.isIndeterminate = state.syncProgress.indeterminate
            }

            is SyncRepository.SyncProgress.ParsingEmojis -> {
                binding.syncingProgress.isVisible = true
                binding.syncingProgress.max = state.syncProgress.max
                progressAnimator.apply { setIntValues(binding.syncingProgress.progress, state.syncProgress.progress) }.start()
                binding.syncingProgress.isIndeterminate = state.syncProgress.indeterminate
            }
        }
    }

    // TODO change this to a PopupWindow
    override fun showNightModeDialog() = nightModeDialog.show(activity!!)

    override fun showStartTimePicker(hour: Int, minute: Int) {
        TimePickerDialog(activity, { _, newHour, newMinute ->
            startTimeSelectedSubject.onNext(Pair(newHour, newMinute))
        }, hour, minute, DateFormat.is24HourFormat(activity)).show()
    }

    override fun showEndTimePicker(hour: Int, minute: Int) {
        TimePickerDialog(activity, { _, newHour, newMinute ->
            endTimeSelectedSubject.onNext(Pair(newHour, newMinute))
        }, hour, minute, DateFormat.is24HourFormat(activity)).show()
    }

    override fun showTextSizePicker() = textSizeDialog.show(activity!!)

    override fun showDelayDurationDialog() = sendDelayDialog.show(activity!!)

    override fun showSignatureDialog(signature: String) = signatureDialog.setText(signature).show()

    override fun showMmsSizePicker() = mmsSizeDialog.show(activity!!)

    override fun showMessageLinkHandlingDialogPicker() = messageLinkHandlingDialog.show(activity!!)

    override fun showSwipeActions() {
        router.pushController(RouterTransaction.with(SwipeActionsController())
                .pushChangeHandler(QkChangeHandler(motionPolicy.enabled()))
                .popChangeHandler(QkChangeHandler(motionPolicy.enabled())))
    }

    override fun showThemePicker() {
        router.pushController(RouterTransaction.with(ThemePickerController())
                .pushChangeHandler(QkChangeHandler(motionPolicy.enabled()))
                .popChangeHandler(QkChangeHandler(motionPolicy.enabled())))
    }

    override fun showThemeSourceDialog() = themeSourceDialog.show(activity!!)

    override fun showFontFamilyDialog() = fontFamilyDialog.show(activity!!)

    override fun showAvatarShapeDialog() = avatarShapeDialog.show(activity!!)

    override fun showEnterBehaviorDialog() = enterBehaviorDialog.show(activity!!)

    override fun showChatStyle() {
        router.pushController(RouterTransaction.with(ChatStyleController())
                .pushChangeHandler(QkChangeHandler(motionPolicy.enabled()))
                .popChangeHandler(QkChangeHandler(motionPolicy.enabled())))
    }

    override fun showAbout() {
        router.pushController(RouterTransaction.with(AboutController())
                .pushChangeHandler(QkChangeHandler(motionPolicy.enabled()))
                .popChangeHandler(QkChangeHandler(motionPolicy.enabled())))
    }

}
