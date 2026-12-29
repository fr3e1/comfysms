/*
 * Copyright (C) 2025
 *
 * This file is part of QUIK.
 *
 * QUIK is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * QUIK is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with QUIK.  If not, see <http://www.gnu.org/licenses/>.
 */
package dev.octoshrimpy.quik.worker

import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.Telephony.Mms
import androidx.core.net.toUri
import androidx.work.ForegroundInfo
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.android.mms.service_alt.DownloadRequest
import com.android.mms.service_alt.MmsConfig
import com.android.mms.service_alt.MmsConfig.Overridden
import com.google.android.mms.ContentType
import com.google.android.mms.pdu_alt.NotificationInd
import com.google.android.mms.pdu_alt.PduParser
import com.google.android.mms.pdu_alt.PduPersister
import com.google.android.mms.pdu_alt.RetrieveConf
import dev.octoshrimpy.quik.blocking.BlockingClient
import dev.octoshrimpy.quik.interactor.UpdateBadge
import dev.octoshrimpy.quik.manager.ActiveConversationManager
import dev.octoshrimpy.quik.manager.MmsDownloadManager
import dev.octoshrimpy.quik.manager.NotificationManager
import dev.octoshrimpy.quik.manager.ShortcutManager
import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.mms.MmsAcknowledger
import dev.octoshrimpy.quik.mms.MmsStoreLock
import dev.octoshrimpy.quik.mms.ReceiveFailures
import dev.octoshrimpy.quik.mms.PushLookup
import dev.octoshrimpy.quik.mms.ReceiveMmsFlow
import dev.octoshrimpy.quik.mms.Retrieved
import dev.octoshrimpy.quik.model.Message
import dev.octoshrimpy.quik.repository.ContactRepository
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.MessageContentFilterRepository
import dev.octoshrimpy.quik.repository.MessageRepository
import dev.octoshrimpy.quik.repository.SyncRepository
import dev.octoshrimpy.quik.util.Preferences
import timber.log.Timber
import java.io.File
import javax.inject.Inject

class ReceiveMmsWorker(appContext: Context, workerParams: WorkerParameters)
    : Worker(appContext, workerParams) {
    companion object {
        const val INPUT_DATA_SUBSCRIPTION_ID = "subscriptionId"
        const val INPUT_DATA_EXTRA_FILE_PATH = "filePath"
        const val INPUT_DATA_EXTRA_LOCATION_URL = "locationUrl"
        const val INPUT_DATA_EXTRA_URI = "extraUri"
        const val INPUT_DATA_RESULT_CODE = "resultCode"
        const val INPUT_DATA_ATTEMPT = "attempt"
        private const val SPARE_BYTES = 16L * 1024 * 1024
    }

    @Inject lateinit var activeConversationManager: ActiveConversationManager
    @Inject lateinit var conversationRepo: ConversationRepository
    @Inject lateinit var blockingClient: BlockingClient
    @Inject lateinit var prefs: Preferences
    @Inject lateinit var syncRepo: SyncRepository
    @Inject lateinit var messageRepo: MessageRepository
    @Inject lateinit var notificationManager: NotificationManager
    @Inject lateinit var updateBadge: UpdateBadge
    @Inject lateinit var shortcutManager: ShortcutManager
    @Inject lateinit var filterRepo: MessageContentFilterRepository
    @Inject lateinit var contactsRepo: ContactRepository
    @Inject lateinit var downloads: MmsDownloadManager

    override fun doWork(): Result {
        Timber.v("started")

        val filePath = inputData.getString(INPUT_DATA_EXTRA_FILE_PATH).orEmpty()
        val location = inputData.getString(INPUT_DATA_EXTRA_LOCATION_URL).orEmpty()
        val indUri = inputData.getString(INPUT_DATA_EXTRA_URI).orEmpty()
        if (filePath.isEmpty() || location.isEmpty() || indUri.isEmpty()) {
            Timber.e("mms receive work with missing input")
            return Result.failure(inputData)
        }

        val steps = Download(File(filePath), location, indUri.toUri())
        return try {
            // work queued by an older version has no result code: its file decides
            val resultCode = inputData.getInt(INPUT_DATA_RESULT_CODE, Activity.RESULT_OK)
            when (ReceiveMmsFlow(steps).run(resultCode, runAttemptCount)) {
                ReceiveMmsFlow.Status.DONE -> Result.success()
                ReceiveMmsFlow.Status.RETRY -> Result.retry()
            }
        } catch (t: Throwable) {
            Timber.e("mms receive worker failed: ${t.javaClass.simpleName}") // log-ok: exception class name
            if (runAttemptCount < ReceiveMmsFlow.MAX_RUNS - 1) return Result.retry()
            // last run: leave neither the file nor a row that says it is still downloading
            steps.deleteFile()
            try {
                steps.downloadFailed(MmsDownloadPolicy.Outcome.TRANSIENT)
            } catch (again: Throwable) {
                Timber.e("mms failure not recorded: ${again.javaClass.simpleName}") // log-ok: exception class name
            }
            Result.failure(inputData)
        }
    }

    private inner class Download(
        private val file: File,
        private val location: String,
        private val indUri: Uri
    ) : ReceiveMmsFlow.Steps<Message> {

        private val subId = inputData.getInt(INPUT_DATA_SUBSCRIPTION_ID, -1)
        private val config by lazy { Overridden(MmsConfig(applicationContext), null) }
        private var data = ByteArray(0)
        private var messageId = ""
        private var notificationInd: NotificationInd? = null

        override fun read(): Retrieved? {
            if (!file.isFile || file.length() == 0L) return null
            data = file.readBytes()
            val conf = checkNotNull(
                PduParser(data, config.supportMmsContentDisposition).parse() as? RetrieveConf
            ) { "not an m-retrieve-conf" }
            messageId = conf.messageId?.let { String(it, Charsets.ISO_8859_1) }.orEmpty()
            val body = conf.body
            val hasContent = body != null && (0 until body.partsNum).any { index ->
                body.getPart(index).contentType?.let { String(it) } != ContentType.APP_SMIL
            }
            return Retrieved(conf.retrieveStatus, hasContent)
        }

        override fun badBody() = ReceiveFailures.recordBadBody(applicationContext, ContentUris.parseId(indUri))

        // the telephony provider only reports that storing failed, so look at the disk it shares with us
        override fun isStorageFull(): Boolean =
            applicationContext.filesDir.usableSpace < 2L * data.size + SPARE_BYTES

        override fun waitForSpace() {
            file.setLastModified(System.currentTimeMillis()) // housekeeping removes old cache files
            ReceiveFailures.recordStorageFull(applicationContext, ContentUris.parseId(indUri))
            downloadFailed(MmsDownloadPolicy.Outcome.TRANSIENT)
        }

        override fun store(): Long? = synchronized(MmsStoreLock) {
            // load before persisting, which deletes the notification row
            notificationInd = try {
                PduPersister.getPduPersister(applicationContext).load(indUri) as? NotificationInd
            } catch (e: Exception) {
                Timber.w("mms notification not loaded: ${e.javaClass.simpleName}") // log-ok: exception class name
                null
            }

            val existing = findStored()
            val id = if (existing != null) {
                applicationContext.contentResolver.delete(
                    ContentUris.withAppendedId(Mms.CONTENT_URI, ContentUris.parseId(indUri)),
                    "${Mms.MESSAGE_TYPE} = ${MmsDownloadPolicy.TYPE_NOTIFICATION_IND}", null
                )
                existing
            } else {
                DownloadRequest.persist(applicationContext, data, config, location, subId, null)
                    ?.let(ContentUris::parseId)
                    ?: return@synchronized null
            }

            // later pushes and reruns find the message by this
            val values = ContentValues(1).apply { put(Mms.CONTENT_LOCATION, location) }
            applicationContext.contentResolver
                .update(ContentUris.withAppendedId(Mms.CONTENT_URI, id), values, null, null)
            id
        }

        private fun findStored(): Long? {
            val oldest = System.currentTimeMillis() / 1000 - PushLookup.DUPLICATE_WINDOW_SECONDS
            val sameMessage =
                if (messageId.isEmpty()) "${Mms.CONTENT_LOCATION} = ?"
                else "(${Mms.CONTENT_LOCATION} = ? OR ${Mms.MESSAGE_ID} = ?)"
            return applicationContext.contentResolver.query(
                Mms.CONTENT_URI, arrayOf(Mms._ID),
                "${Mms.MESSAGE_TYPE} = ${PushLookup.TYPE_RETRIEVE_CONF} AND ${Mms.DATE} >= $oldest " +
                        "AND ${Mms.SUBSCRIPTION_ID} = $subId AND $sameMessage",
                listOf(location, messageId).filter { it.isNotEmpty() }.toTypedArray(), null
            )?.use { if (it.moveToFirst()) it.getLong(0) else null }
        }

        override fun sync(id: Long): Message? =
            syncRepo.syncMessage(ContentUris.withAppendedId(Mms.CONTENT_URI, id))

        override fun onStored() = downloads.onDownloadStored(ContentUris.parseId(indUri))

        override fun acknowledge() {
            notificationInd?.let { MmsAcknowledger.acknowledge(applicationContext, it, subId) }
        }

        override fun deliver(message: Message) = this@ReceiveMmsWorker.deliver(message)

        override fun downloadFailed(outcome: MmsDownloadPolicy.Outcome) =
            downloads.onDownloadFailed(indUri, subId, inputData.getInt(INPUT_DATA_ATTEMPT, 1), outcome)

        override fun deleteFile() {
            file.delete()
        }
    }

    /** Blocking, content filters, then notifications for a newly stored message. */
    private fun deliver(message: Message) {
        // TODO: Ideally this is done when we're saving the MMS to ContentResolver
        // This change can be made once we move the MMS storing code to the Data module
        if (activeConversationManager.getActiveConversation() == message.threadId) {
            messageRepo.markRead(listOf(message.threadId))
        }

        // Because we use the smsmms library for receiving and storing MMS, we'll need
        // to check if it should be blocked after we've pulled it into realm. If it
        // turns out that it should be dropped, then delete it
        // TODO Don't store blocked messages in the first place
        val action = blockingClient.shouldBlock(message.address).blockingGet()
        val shouldDrop = prefs.drop.get()
        Timber.v("block=$action, drop=$shouldDrop")

        if (action is BlockingClient.Action.Block && shouldDrop) {
            messageRepo.deleteMessages(listOf(message.id))
            return
        }

        when (action) {
            is BlockingClient.Action.Block -> {
                messageRepo.markRead(listOf(message.threadId))
                conversationRepo.markBlocked(listOf(message.threadId), prefs.blockingManager.get(), action.reason)
            }

            is BlockingClient.Action.Unblock -> conversationRepo.markUnblocked(message.threadId)

            else -> Unit
        }

        if (filterRepo.isBlocked(message.getText(), message.address, contactsRepo)) {
            Timber.v("message dropped based on content filters")
            messageRepo.deleteMessages(listOf(message.id))
            return
        }

        // update the conversation
        conversationRepo.updateConversations(listOf(message.threadId))
        val conversation = conversationRepo.getOrCreateConversation(message.threadId) ?: return

        // don't notify (continue) for blocked conversations
        if (conversation.blocked) {
            Timber.v("no notifications for blocked")
            return
        }

        // unarchive conversation if necessary
        if (conversation.archived) {
            Timber.v("conversation unarchived")
            conversationRepo.markUnarchived(listOf(conversation.id))
        }

        // update/create notification
        Timber.v("update/create notification")
        notificationManager.update(conversation.id)

        // update shortcuts
        Timber.v("update shortcuts")
        shortcutManager.updateShortcuts()
        shortcutManager.getOrCreateShortcut(conversation.id)

        // update the badge and widget
        Timber.v("update badge and widget")
        updateBadge.execute(Unit)
    }

    override fun getForegroundInfo() = ForegroundInfo(
        0,
        notificationManager.getForegroundNotificationForWorkersOnOlderAndroids()
    )

}
