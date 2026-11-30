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
package dev.octoshrimpy.quik.common.util

import android.content.Context
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import dev.octoshrimpy.quik.R
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Requests a resource on first use only, then serves it from memory. Pure (no Android classes) so the
 * "no request unless asked" rule is unit tested.
 */
class LazyAsyncResource<T : Any>(private val request: (onLoaded: (T) -> Unit) -> Unit) {

    private var value: T? = null
    private var requested = false
    private val pending = ArrayList<(T) -> Unit>()

    val hasRequested: Boolean get() = requested

    fun get(callback: (T) -> Unit) {
        value?.let { callback(it); return }
        pending.add(callback)
        if (!requested) {
            requested = true
            request { loaded ->
                value = loaded
                pending.toList().forEach { it(loaded) }
                pending.clear()
            }
        }
    }
}

/**
 * Lato comes from a downloadable font (Google Play services). The request is made only the first time Lato is
 * actually needed, so a user on another font family never triggers it.
 */
@Singleton
class FontProvider @Inject constructor(private val context: Context) {

    private val lato = LazyAsyncResource<Typeface> { onLoaded ->
        ResourcesCompat.getFont(context, R.font.lato, object : ResourcesCompat.FontCallback() {
            override fun onFontRetrievalFailed(reason: Int) {
                Timber.w("Font retrieval failed: $reason")
            }

            override fun onFontRetrieved(typeface: Typeface) = onLoaded(typeface)
        }, null)
    }

    fun getLato(callback: (Typeface) -> Unit) = lato.get(callback)

}
