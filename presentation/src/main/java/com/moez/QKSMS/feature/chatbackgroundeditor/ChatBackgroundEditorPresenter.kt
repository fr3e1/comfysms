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

import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dev.octoshrimpy.quik.common.base.QkPresenter
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundImportError
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundRenderer
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundStore
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.Completable
import io.reactivex.Maybe
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.schedulers.Schedulers
import javax.inject.Inject

class ChatBackgroundEditorPresenter @Inject constructor(
    private val prefs: Preferences,
    private val store: ChatBackgroundStore,
    private val renderer: ChatBackgroundRenderer
) : QkPresenter<ChatBackgroundEditorView, ChatBackgroundEditorState>(ChatBackgroundEditorState()) {

    override fun bindIntents(view: ChatBackgroundEditorView) {
        super.bindIntents(view)
        val t = ChatBackgroundEditorLogic.scopeId(view.threadId)

        renderer.changes(t)
            .map { Unit }
            .startWith(Unit)
            .map { ChatBackgroundEditorState.of(t, store.settings(t), renderer.effective(t)) }
            .autoDisposable(view.scope())
            .subscribe { next -> newState { next } }

        // An image imported before M1.1 has no stats yet: compute them when an image scope opens.
        Completable.fromAction { ensureStatsForEffectiveImage(t) }
            .subscribeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe({}, {})

        view.modeSelected()
            .doOnNext { mode -> prefs.chatBackground(t).set(mode) }
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { mode -> if (ChatBackgroundEditorLogic.dropsImage(mode)) store.clearImage(t) }

        view.solidColorSelected()
            .doOnNext { color ->
                prefs.chatBackgroundColor(t).set(color)
                prefs.chatBackground(t).set(Preferences.CHAT_BG_SOLID)
            }
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { store.clearImage(t) }

        view.imageRemoved()
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { store.clearImage(t) }

        view.imagePicked()
            .observeOn(Schedulers.io())
            .flatMapMaybe { uri -> Maybe.fromCallable<ChatBackgroundImportError> { store.importImage(uri, t) } }   // empty = success
            .observeOn(AndroidSchedulers.mainThread())
            .autoDisposable(view.scope())
            .subscribe(view::showImportError)

        view.dimCommitted()
            .autoDisposable(view.scope())
            .subscribe { prefs.chatBackgroundDim(t).set(ChatBackgroundEditorLogic.clampDim(it)) }

        view.blurCommitted()
            .autoDisposable(view.scope())
            .subscribe { prefs.chatBackgroundBlur(t).set(ChatBackgroundEditorLogic.clampBlur(it)) }

        view.zoomCommitted()
            .autoDisposable(view.scope())
            .subscribe { prefs.chatBackgroundZoom(t).set(it.coerceIn(Preferences.CHAT_BG_ZOOM_MIN, Preferences.CHAT_BG_ZOOM_MAX)) }

        view.focusCommitted()
            .autoDisposable(view.scope())
            .subscribe { (x, y) ->
                prefs.chatBackgroundFocusX(t).set(x.coerceIn(0f, 1f))
                prefs.chatBackgroundFocusY(t).set(y.coerceIn(0f, 1f))
            }

        view.autoDimSelected()
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { value -> enableOptIn(t, value) { prefs.chatBackgroundAutoDim(t).set(it) } }

        view.matchColorsSelected()
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { value -> enableOptIn(t, value) { prefs.chatBackgroundMatchColors(t).set(it) } }

        view.resetToGlobalConfirmed()
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { store.resetToGlobal(t) }
    }

    /** Both opt-ins read the image stats, so they must exist before an opt-in is switched on. */
    private fun enableOptIn(threadId: Long, value: Int, write: (Int) -> Unit) {
        if (value == Preferences.TRISTATE_ON) store.ensureStats(renderer.effective(threadId).sourceThreadId)
        write(value)
    }

    private fun ensureStatsForEffectiveImage(threadId: Long) {
        val effective = renderer.effective(threadId)
        if (effective.mode == Preferences.CHAT_BG_IMAGE) store.ensureStats(effective.sourceThreadId)
    }

}
