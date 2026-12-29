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
package dev.octoshrimpy.quik.receiver

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Telephony.Mms
import com.android.mms.transaction.PushReceiver
import com.google.android.mms.pdu_alt.NotificationInd
import com.google.android.mms.pdu_alt.PduPersister
import dagger.android.AndroidInjection
import dev.octoshrimpy.quik.manager.MmsDownloadManager
import dev.octoshrimpy.quik.mms.MmsAcknowledger
import dev.octoshrimpy.quik.mms.MmsStoreLock
import dev.octoshrimpy.quik.mms.PushLookup
import timber.log.Timber
import javax.inject.Inject

class MmsWapPushReceiver : PushReceiver() {
    @Inject lateinit var downloads: MmsDownloadManager

    override fun onReceive(context: Context, intent: Intent) {
        AndroidInjection.inject(this, context)
        super.onReceive(context, intent)
    }

    /** Runs on the push executor, off the main thread. */
    override fun onNotificationInd(context: Context, ind: NotificationInd, subId: Int): Boolean {
        val location = ind.contentLocation?.let { String(it, Charsets.ISO_8859_1) }.orEmpty()
        if (location.isEmpty()) {
            Timber.e("mms push without a content location")
            return true
        }

        val indUri: Uri? = synchronized(MmsStoreLock) {
            when (val decision = PushLookup.decide(rowsFor(context, location), System.currentTimeMillis())) {
                PushLookup.Decision.Duplicate -> null
                is PushLookup.Decision.Reuse -> ContentUris.withAppendedId(Mms.Inbox.CONTENT_URI, decision.id)
                // no thread yet: the download manager assigns one only if there is something to show
                PushLookup.Decision.Persist -> PduPersister.getPduPersister(context)
                    .persist(ind, Mms.Inbox.CONTENT_URI, false, true, null, subId)
            }
        }

        if (indUri == null) MmsAcknowledger.acknowledge(context, ind, subId)
        else downloads.onNotification(indUri, subId)
        return true
    }

    /** A failed lookup counts as nothing found: a message shown twice is better than one lost. */
    private fun rowsFor(context: Context, location: String): List<PushLookup.Row> = try {
        context.contentResolver.query(
            Mms.CONTENT_URI, arrayOf(Mms._ID, Mms.MESSAGE_TYPE, Mms.DATE),
            "${Mms.CONTENT_LOCATION} = ?", arrayOf(location), null
        )?.use { cursor ->
            generateSequence { if (cursor.moveToNext()) cursor else null }
                .map { PushLookup.Row(it.getLong(0), it.getInt(1), it.getLong(2)) }
                .toList()
        }.orEmpty()
    } catch (e: Exception) {
        Timber.e("mms duplicate lookup failed: ${e.javaClass.simpleName}") // log-ok: exception class name
        emptyList()
    }
}
