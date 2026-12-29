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

import dev.octoshrimpy.quik.worker.MmsSendWatchdogWorker
import dev.octoshrimpy.quik.media.MmsSendError
import com.google.android.mms.pdu_alt.SendConf
import com.google.android.mms.pdu_alt.PduParser
import com.google.android.mms.pdu_alt.PduHeaders
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.klinker.android.send_message.MmsSentReceiver.EXTRA_FILE_PATH
import dagger.android.AndroidInjection
import dev.octoshrimpy.quik.interactor.MarkFailed
import dev.octoshrimpy.quik.interactor.MarkSent
import dev.octoshrimpy.quik.repository.MessageRepository
import timber.log.Timber
import java.io.File
import javax.inject.Inject

class MessageSentReceiver : BroadcastReceiver() {
    companion object {
        const val EXTRA_QUIK_MESSAGE_ID = "messageId"
        const val EXTRA_IS_NOTIFY = "isNotify"
        /** An [MmsSendError] code for a message that never reached the system. */
        const val EXTRA_LOCAL_ERROR = "localError"

        /**
         * The error code to record for a send result, or null when the message was sent. [responseStatus] is the
         * MMSC's answer, null when there is none. Partial success counts as sent: a resend would reach some twice.
         */
        fun failureCode(localError: Int, resultCode: Int, responseStatus: Int?, httpStatus: Int = 0): Int? = when {
            localError > 0 -> localError
            // The platform reports a dropped connection and a refusal by the MMSC alike; only a refusal has a status
            resultCode == SmsManager.MMS_ERROR_HTTP_FAILURE && httpStatus >= 400 -> MmsSendError.CODE_REJECTED
            resultCode != Activity.RESULT_OK -> resultCode
            responseStatus == null || MmsSendError.isAccepted(responseStatus) -> null
            responseStatus == PduHeaders.RESPONSE_STATUS_ERROR_TRANSIENT_PARTIAL_SUCCESS -> null
            else -> MmsSendError.CODE_REJECTED
        }

        /**
         * Whether a success may be recorded. A failed message stays failed, except after a timeout: one failed part of
         * a multipart SMS must not be undone by a later part that went through.
         */
        fun mayMarkSent(inFailedBox: Boolean, errorCode: Int): Boolean =
            !inFailedBox || errorCode == MmsSendError.CODE_TIMEOUT

        /** Whether a failure may be recorded. A timeout only applies to a message that is still waiting to be sent. */
        fun mayMarkFailed(isSms: Boolean, boxId: Int, code: Int): Boolean {
            val failedBox = if (isSms) Sms.MESSAGE_TYPE_FAILED else Mms.MESSAGE_BOX_FAILED
            if (code != MmsSendError.CODE_TIMEOUT) return boxId != failedBox
            return if (isSms) boxId == Sms.MESSAGE_TYPE_OUTBOX || boxId == Sms.MESSAGE_TYPE_QUEUED
            else boxId == Mms.MESSAGE_BOX_OUTBOX
        }
    }

    @Inject lateinit var markSent: MarkSent
    @Inject lateinit var markFailed: MarkFailed
    @Inject lateinit var messageRepo: MessageRepository

    override fun onReceive(context: Context, intent: Intent) {
        AndroidInjection.inject(this, context)

        Timber.v("received")

        // if have EXTRA_FILE_PATH then need to delete mms cache file
        intent.extras?.getString(EXTRA_FILE_PATH)?.let { filePath ->
            Timber.v("delete mms temp file $filePath")
            File(filePath).delete()
        }

        if (intent.extras?.getInt(EXTRA_IS_NOTIFY, -1) != -1) {
            Timber.v("notify message sent resultcode $resultCode")
            return
        }

        val messageId = intent.getLongExtra(EXTRA_QUIK_MESSAGE_ID, 0)
        if (messageId <= 0) {
            Timber.e("couldn't get message id")
            return
        }

        val failure = failureCode(intent.getIntExtra(EXTRA_LOCAL_ERROR, 0), resultCode, responseStatus(intent),
            intent.getIntExtra(SmsManager.EXTRA_MMS_HTTP_STATUS, 0))
        Timber.v("resultcode: $resultCode, failure: $failure")

        MmsSendWatchdogWorker.cancel(context, messageId)

        val pendingResult = goAsync()
        val finish = { pendingResult.finish() }
        val finishOnError: (Throwable) -> Unit = { pendingResult.finish() }

        if (failure == null) markSent.executeWithResult(messageId, finish, finishOnError)
        else markFailed.executeWithResult(MarkFailed.Params(messageId, failure), finish, finishOnError)
    }

    private fun responseStatus(intent: Intent): Int? = try {
        intent.getByteArrayExtra(SmsManager.EXTRA_MMS_DATA)
            ?.let { (PduParser(it).parse() as? SendConf)?.responseStatus }
    } catch (e: Exception) {
        Timber.w(e, "unreadable send confirmation")
        null
    }

}
