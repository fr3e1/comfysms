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

import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dev.octoshrimpy.quik.common.base.QkPresenter
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundImportError
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundStore
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Maybe
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.schedulers.Schedulers
import javax.inject.Inject

class ChatStylePresenter @Inject constructor(
    private val prefs: Preferences,
    private val store: ChatBackgroundStore
) : QkPresenter<ChatStyleView, ChatStyleState>(ChatStyleState()) {

    init {
        disposables += prefs.chatBackground.asObservable()
            .subscribe { mode -> newState { copy(hasImage = mode == Preferences.CHAT_BG_IMAGE) } }
    }

    override fun bindIntents(view: ChatStyleView) {
        super.bindIntents(view)

        view.bubbleStyleSelected()
            .autoDisposable(view.scope())
            .subscribe { prefs.bubbleStyle.set(it) }

        view.incomingColorSelected()
            .autoDisposable(view.scope())
            .subscribe { prefs.bubbleInColor.set(it) }

        view.outgoingColorSelected()
            .autoDisposable(view.scope())
            .subscribe { prefs.bubbleOutColor.set(it) }

        view.timestampModeSelected()
            .autoDisposable(view.scope())
            .subscribe { prefs.timestampMode.set(it) }

        view.avatarsInChatToggled()
            .autoDisposable(view.scope())
            .subscribe { prefs.avatarsInChat.set(it) }

        view.backgroundModeSelected()
            .doOnNext { mode -> prefs.chatBackground.set(mode) }
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { store.clearImage() }   // leaving image mode: drop the stored copy

        view.backgroundColorSelected()
            .doOnNext { color ->
                prefs.chatBackgroundColor.set(color)
                prefs.chatBackground.set(Preferences.CHAT_BG_SOLID)
            }
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { store.clearImage() }

        view.imageRemoved()
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { store.clearImage() }

        view.imagePicked()
            .observeOn(Schedulers.io())
            .flatMapMaybe { uri -> Maybe.fromCallable<ChatBackgroundImportError> { store.importImage(uri) } }   // empty = success
            .observeOn(AndroidSchedulers.mainThread())
            .autoDisposable(view.scope())
            .subscribe(view::showImportError)
    }

}
