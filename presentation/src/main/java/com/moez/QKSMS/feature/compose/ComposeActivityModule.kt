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
package dev.octoshrimpy.quik.feature.compose

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.ViewModel
import dagger.Module
import dagger.Provides
import dagger.multibindings.IntoMap
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.security.ExternalIntentPolicy
import dev.octoshrimpy.quik.common.security.UriSafety
import dev.octoshrimpy.quik.common.security.isSafeIncomingAttachment
import dev.octoshrimpy.quik.injection.ViewModelKey
import dev.octoshrimpy.quik.model.Attachment
import timber.log.Timber
import javax.inject.Named

@Module
class ComposeActivityModule {

    /**
     * True when the activity was launched through the exported share alias, i.e. by another app. Such
     * launches must ignore every internal extra (see [ExternalIntentPolicy.INTERNAL_EXTRAS]).
     */
    // caps for launches from other apps (keep equal to ExternalIntentPolicy.MAX_EXTERNAL_* once foundation adds them)
    private val MAX_EXTERNAL_ATTACHMENTS = 10
    private val MAX_EXTERNAL_RECIPIENTS = 20

    private fun notifyDropped(activity: ComposeActivity) =
        Toast.makeText(activity, R.string.comfy_chat_share_limit_toast, Toast.LENGTH_LONG).show()

    private fun capRecipients(activity: ComposeActivity, addresses: List<String>): List<String> {
        if (!isExternal(activity) || addresses.size <= MAX_EXTERNAL_RECIPIENTS) return addresses
        notifyDropped(activity)
        return addresses.take(MAX_EXTERNAL_RECIPIENTS)
    }

    private fun isExternal(activity: ComposeActivity): Boolean =
        ExternalIntentPolicy.isExternal(activity.intent.component?.className)

    @Provides
    @Named("query")
    fun provideQuery(activity: ComposeActivity): String =
        if (isExternal(activity)) "" else activity.intent.extras?.getString("query") ?: ""

    @Provides
    @Named("threadId")
    fun provideThreadId(activity: ComposeActivity): Long =
        if (isExternal(activity)) 0L else activity.intent.extras?.getLong("threadId") ?: 0L

    @Provides
    @Named("addresses")
    fun provideAddresses(activity: ComposeActivity): List<String> =
        capRecipients(activity, provideUncappedAddresses(activity))

    private fun provideUncappedAddresses(activity: ComposeActivity): List<String> =
        if ((activity.intent?.data?.scheme == "sms") || (activity.intent?.data?.scheme == "smsto"))
            activity.intent?.data
                ?.schemeSpecificPart
                ?.removeSuffix("?${activity.intent?.data?.query}")
                ?.split(",", ";")
                ?.filter { it.isNotEmpty() }
                ?: listOf()
        else
            listOf()

    @Provides
    @Named("text")
    fun provideSharedText(activity: ComposeActivity): String {
        val retVal = StringBuilder()

        // from subject, if passed in intent
        retVal.append(activity.intent?.getStringExtra(Intent.EXTRA_SUBJECT) ?: "")
        if (retVal.isNotEmpty())
            retVal.append("\n")

        // from extra_text or sms_body extras, if passed in intent
        retVal.append(
            activity.intent?.extras?.getString(Intent.EXTRA_TEXT)
                ?: activity.intent?.extras?.getString("sms_body")
                ?: "")

        // from body param value(s) if intent data uri is like
        // sms:12345678?body=hello%20there&body=goodbye
        if ((activity.intent?.data?.scheme == "sms") || (activity.intent?.data?.scheme == "smsto"))
            retVal.append(
                activity.intent?.data?.query
                    ?.split("&")
                    ?.filter { it.startsWith("body=") }
                    ?.joinToString("\n") { it.removePrefix("body=") }
                    ?: ""
            )

        return if (isExternal(activity))
            retVal.toString().take(ExternalIntentPolicy.MAX_SHARED_TEXT_CHARS)
        else
            retVal.toString()
    }

    @Provides
    @Named("attachments")
    fun provideSharedAttachments(activity: ComposeActivity): List<Attachment> {
        val uris = mutableListOf<Uri>()
        when (activity.intent.action) {
            Intent.ACTION_SEND -> {
                activity.intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)?.run(uris::add)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                activity.intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.run(uris::addAll)
            }
        }
        if (!isExternal(activity))
            return uris.map { Attachment(activity, it) }

        val safeUris = uris.filter { UriSafety.isSafeIncomingAttachment(it, activity) }
        if (safeUris.size != uris.size)
            Timber.w("Dropped ${uris.size - safeUris.size} unsafe shared attachment(s)")
        val cappedUris = safeUris.take(MAX_EXTERNAL_ATTACHMENTS)
        if (cappedUris.size != safeUris.size) notifyDropped(activity)
        return cappedUris.map { Attachment(activity, it) }
    }

    @Provides
    @Named("mode")
    fun provideSharedAction(activity: ComposeActivity): String =
        if (isExternal(activity)) "" else activity.intent.getStringExtra("mode") ?: ""

    @Provides
    @Named("subscriptionId")
    fun provideSubscriptionId(activity: ComposeActivity): Int =
        if (isExternal(activity)) -1 else activity.intent.getIntExtra("subscriptionId", -1)

    @Provides
    @Named("sendAsGroup")
    fun provideSendAsGroup(activity: ComposeActivity): Boolean? =
        if (isExternal(activity) || !activity.intent.hasExtra("sendAsGroup")) null
        else activity.intent.getBooleanExtra("sendAsGroup", false)

    @Provides
    @Named("scheduleDateTime")
    fun provideSharedScheduleDateTime(activity: ComposeActivity): Long =
        if (isExternal(activity)) 0L else activity.intent.getLongExtra("scheduleDateTime", 0L)

    @Provides
    @IntoMap
    @ViewModelKey(ComposeViewModel::class)
    fun provideComposeViewModel(viewModel: ComposeViewModel): ViewModel = viewModel

}
