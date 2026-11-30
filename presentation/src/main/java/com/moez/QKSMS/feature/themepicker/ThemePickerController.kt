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
package dev.octoshrimpy.quik.feature.themepicker

import android.animation.ObjectAnimator
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import com.google.android.material.snackbar.Snackbar
import com.jakewharton.rxbinding2.view.clicks
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.base.QkController
import dev.octoshrimpy.quik.common.motion.Motion
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import dev.octoshrimpy.quik.common.motion.beginStyleTransition
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.common.util.extensions.dpToPx
import dev.octoshrimpy.quik.common.util.extensions.setBackgroundTint
import dev.octoshrimpy.quik.common.util.extensions.setTint
import dev.octoshrimpy.quik.common.util.extensions.setVisible
import dev.octoshrimpy.quik.databinding.ThemePickerControllerBinding
import dev.octoshrimpy.quik.feature.themepicker.injection.ThemePickerModule
import dev.octoshrimpy.quik.injection.appComponent
import io.reactivex.Observable
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import javax.inject.Inject

class ThemePickerController(
    val recipientId: Long = 0L
) : QkController<ThemePickerControllerBinding, ThemePickerView, ThemePickerState, ThemePickerPresenter>(), ThemePickerView {

    override fun inflateBinding(inflater: LayoutInflater, container: ViewGroup): ThemePickerControllerBinding =
        ThemePickerControllerBinding.inflate(inflater, container, false)

    @Inject override lateinit var presenter: ThemePickerPresenter

    @Inject
    lateinit var colors: Colors
    @Inject
    lateinit var motionPolicy: MotionPolicy

    @Inject
    lateinit var themeAdapter: ThemeAdapter
    @Inject
    lateinit var themePagerAdapter: ThemePagerAdapter

    private var currentColor = -1
    private var dynamicSelectedNow = false

    init {
        appComponent
                .themePickerBuilder()
                .themePickerModule(ThemePickerModule(this))
                .build()
                .inject(this)
    }

    override fun onViewCreated() {
        binding.pager.offscreenPageLimit = 1
        binding.pager.adapter = themePagerAdapter
        binding.tabs.pager = binding.pager

        themeAdapter.data = colors.materialColors

        binding.materialColors.layoutManager = LinearLayoutManager(activity)
        binding.materialColors.adapter = themeAdapter
    }

    override fun onAttach(view: View) {
        super.onAttach(view)
        presenter.bindIntents(this)
        setTitle(R.string.title_theme)
        showBackButton(true)

        themedActivity?.supportActionBar?.let { toolbar ->
            setToolbarElevation(toolbar, 0f)
        }
    }

    override fun onDetach(view: View) {
        super.onDetach(view)

        themedActivity?.supportActionBar?.let { toolbar ->
            setToolbarElevation(toolbar, 8.dpToPx(toolbar.themedContext).toFloat())
        }
    }

    /** Animated only while the in-app animations toggle and the system animator scale allow it. */
    private fun setToolbarElevation(toolbar: androidx.appcompat.app.ActionBar, target: Float) {
        if (motionPolicy.enabled()) {
            ObjectAnimator.ofFloat(toolbar, "elevation", toolbar.elevation, target)
                    .setDuration(motionPolicy.duration(Motion.DURATION_SHORT))
                    .start()
        } else {
            toolbar.elevation = target
        }
    }

    override fun dynamicSelected(): Observable<*> = binding.dynamicRow.clicks()

    override fun themeSelected(): Observable<Int> = themeAdapter.colorSelected

    override fun hsvThemeSelected(): Observable<Int> = binding.hsvPicker.picker.selectedColor

    override fun clearHsvThemeClicks(): Observable<*> = binding.hsvPicker.clear.clicks()

    override fun applyHsvThemeClicks(): Observable<*> = binding.hsvPicker.apply.clicks()

    override fun render(state: ThemePickerState) {
        // Crossfade the Dynamic swatch and check when the selection changes
        binding.dynamicRow.beginStyleTransition(motionPolicy)
        binding.dynamicRow.setVisible(state.dynamicVisible)
        binding.dynamicSwatch.setBackgroundTint(state.dynamicColor.takeIf { it != 0 })
        binding.dynamicCheck.setVisible(state.dynamicSelected)
        binding.dynamicCheck.setTint(if (state.dynamicColor != 0) colors.textPrimaryOnThemeForColor(state.dynamicColor) else null)
        dynamicSelectedNow = state.dynamicSelected
        updatePaletteSelection()

        binding.tabs.setRecipientId(state.recipientId)

        binding.hsvPicker.hex.setText(Integer.toHexString(state.newColor).takeLast(6))

        (binding.hsvPicker.root as ViewGroup).beginStyleTransition(motionPolicy)
        binding.hsvPicker.applyGroup.setVisible(state.applyThemeVisible)
        binding.hsvPicker.apply.setBackgroundTint(state.newColor)
        binding.hsvPicker.apply.setTextColor(state.newTextColor)
    }

    private fun updatePaletteSelection() {
        val selected = if (dynamicSelectedNow) -1 else currentColor
        if (themeAdapter.selectedColor != selected) themeAdapter.selectedColor = selected
    }

    override fun setCurrentTheme(color: Int) {
        currentColor = color
        binding.hsvPicker.picker.setColor(color)
        updatePaletteSelection()
    }

}
