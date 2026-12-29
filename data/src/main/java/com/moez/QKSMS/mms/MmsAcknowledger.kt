/*
 * Copyright (C) 2026 ComfySMS contributors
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
package dev.octoshrimpy.quik.mms

import android.app.PendingIntent
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import com.google.android.mms.pdu_alt.AcknowledgeInd
import com.google.android.mms.pdu_alt.EncodedStringValue
import com.google.android.mms.pdu_alt.NotificationInd
import com.google.android.mms.pdu_alt.NotifyRespInd
import com.google.android.mms.pdu_alt.PduComposer
import com.google.android.mms.pdu_alt.PduHeaders
import com.klinker.android.send_message.MmsSentReceiver
import com.klinker.android.send_message.SmsManagerFactory
import com.klinker.android.send_message.Utils
import dev.octoshrimpy.quik.receiver.MessageSentReceiver
import timber.log.Timber
import java.io.File
import java.util.UUID

/** Tells the MMSC a message arrived, with m-acknowledge-ind and m-notifyresp-ind. */
object MmsAcknowledger {

    fun acknowledge(context: Context, ind: NotificationInd, subId: Int) {
        // without a transaction id the MMSC doesn't expect an answer
        val transactionId = ind.transactionId ?: return

        send(context, ind, subId) {
            AcknowledgeInd(PduHeaders.CURRENT_MMS_VERSION, transactionId).apply {
                // insert the 'from' address per spec
                from = EncodedStringValue(Utils.getMyPhoneNumber(context).orEmpty())
            }.let { PduComposer(context, it).make() }
        }
        send(context, ind, subId) {
            NotifyRespInd(PduHeaders.CURRENT_MMS_VERSION, transactionId, PduHeaders.STATUS_RETRIEVED)
                .let { PduComposer(context, it).make() }
        }
    }

    /** A failed answer is only logged: the MMSC then pushes again, which is acknowledged as a duplicate. */
    private fun send(context: Context, ind: NotificationInd, subId: Int, pdu: () -> ByteArray) {
        val file = File(context.cacheDir, "send.notify.${UUID.randomUUID()}.dat")
        try {
            file.writeBytes(pdu())
            val contentUri = Uri.Builder()
                .scheme(ContentResolver.SCHEME_CONTENT)
                .authority("${context.packageName}.MmsFileProvider")
                .path(file.name)
                .build()
            val location = if (com.android.mms.MmsConfig.getNotifyWapMMSC()) String(ind.contentLocation) else null
            val sent = Intent(context, MessageSentReceiver::class.java)
                .setData(contentUri) // makes the pending intent unique
                .putExtra(MmsSentReceiver.EXTRA_FILE_PATH, file.absolutePath)
                .putExtra(MessageSentReceiver.EXTRA_IS_NOTIFY, 1)

            SmsManagerFactory.createSmsManager(subId).sendMultimediaMessage(
                context, contentUri, location, null,
                PendingIntent.getBroadcast(
                    context, 0, sent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
        } catch (e: Exception) {
            Timber.e("mms acknowledgement not sent: ${e.javaClass.simpleName}") // log-ok: exception class name
            file.delete()
        }
    }
}
