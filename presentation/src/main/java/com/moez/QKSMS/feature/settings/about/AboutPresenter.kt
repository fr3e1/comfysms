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
package dev.octoshrimpy.quik.feature.settings.about

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.ExternalNavigator
import dev.octoshrimpy.quik.common.base.QkPresenter
import timber.log.Timber
import javax.inject.Inject

class AboutPresenter @Inject constructor(
    private val context: Context,
    private val externalNavigator: ExternalNavigator
) : QkPresenter<AboutView, Unit>(Unit) {

    override fun bindIntents(view: AboutView) {
        super.bindIntents(view)

        view.preferenceClicks()
                .autoDisposable(view.scope())
                .subscribe { preference ->
                    when (preference.id) {
                        R.id.developer -> externalNavigator.showDeveloper()

                        R.id.source -> externalNavigator.showSourceCode()

                        R.id.changelog -> externalNavigator.showChangelog()

                        R.id.contact -> externalNavigator.showSupport()

                        R.id.license -> externalNavigator.showLicense()

                        R.id.comfyQuik -> openLink(R.string.comfy_about_quik_link)

                        R.id.comfyQksms -> openLink(R.string.comfy_about_qksms_link)
                    }
                }
    }

    private fun openLink(urlRes: Int) {
        val intent = Intent(Intent.ACTION_VIEW, context.getString(urlRes).toUri())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No app to open the project link")
        }
    }

}