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

import android.os.Build
import com.f2prateek.rx.preferences2.Preference
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dev.octoshrimpy.quik.common.Navigator
import dev.octoshrimpy.quik.common.base.QkPresenter
import dev.octoshrimpy.quik.common.theme.DynamicColorSource
import dev.octoshrimpy.quik.common.theme.ThemeResolver
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.manager.WidgetManager
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.rxkotlin.Observables
import javax.inject.Inject
import javax.inject.Named

class ThemePickerPresenter @Inject constructor(
    private val prefs: Preferences,
    @Named("recipientId") private val recipientId: Long,
    private val colors: Colors,
    private val dynamicColorSource: DynamicColorSource,
    private val navigator: Navigator,
    private val widgetManager: WidgetManager
) : QkPresenter<ThemePickerView, ThemePickerState>(ThemePickerState(recipientId = recipientId)) {

    private val theme: Preference<Int> = prefs.theme(recipientId)

    /** The global picker chooses the theme source; the per-conversation picker only writes theme_<id>. */
    private fun useCustomSource() {
        if (recipientId == 0L) prefs.themeSource.set(Preferences.THEME_SOURCE_CUSTOM)
    }

    override fun bindIntents(view: ThemePickerView) {
        super.bindIntents(view)

        // Dynamic (wallpaper) choice: global picker only, API 31+
        val dynamicVisible = recipientId == 0L && ThemeResolver.dynamicAvailable(Build.VERSION.SDK_INT)
        prefs.themeSource.asObservable()
                .autoDisposable(view.scope())
                .subscribe { source ->
                    newState {
                        copy(dynamicVisible = dynamicVisible,
                                dynamicSelected = dynamicVisible && source == Preferences.THEME_SOURCE_DYNAMIC,
                                dynamicColor = dynamicColorSource.primary() ?: 0)
                    }
                }

        view.dynamicSelected()
                .filter { dynamicVisible }
                .autoDisposable(view.scope())
                .subscribe {
                    prefs.themeSource.set(Preferences.THEME_SOURCE_DYNAMIC)
                    widgetManager.updateTheme()
                }

        theme.asObservable()
                .autoDisposable(view.scope())
                .subscribe { color -> view.setCurrentTheme(color) }

        // Update the theme when a material theme is clicked
        view.themeSelected()
                .autoDisposable(view.scope())
                .subscribe { color ->
                    theme.set(color)
                    useCustomSource()
                    if (recipientId == 0L) {
                        widgetManager.updateTheme()
                    }
                }

        // Update the color of the apply button
        view.hsvThemeSelected()
                .doOnNext { color -> newState { copy(newColor = color) } }
                .map { color -> colors.textPrimaryOnThemeForColor(color) }
                .doOnNext { color -> newState { copy(newTextColor = color) } }
                .autoDisposable(view.scope())
                .subscribe()

        // Toggle the visibility of the apply group
        Observables.combineLatest(theme.asObservable(), view.hsvThemeSelected()) { old, new -> old != new }
                .autoDisposable(view.scope())
                .subscribe { themeChanged -> newState { copy(applyThemeVisible = themeChanged) } }

        // Update the theme, when apply is clicked
        view.applyHsvThemeClicks()
            .withLatestFrom(view.hsvThemeSelected()) { _, color ->
                theme.set(color)
                useCustomSource()
                if (recipientId == 0L) {
                    widgetManager.updateTheme()
                }
            }
            .autoDisposable(view.scope())
            .subscribe()

        // Reset the theme
        view.clearHsvThemeClicks()
                .withLatestFrom(theme.asObservable()) { _, color -> color }
                .autoDisposable(view.scope())
                .subscribe { color -> view.setCurrentTheme(color) }
    }

}