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
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Telephony.Mms
import android.telephony.SmsManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.google.android.mms.pdu_alt.EncodedStringValue
import com.google.android.mms.pdu_alt.PduHeaders
import com.google.android.mms.pdu_alt.PduPersister
import com.klinker.android.send_message.MmsReceivedReceiver.EXTRA_FILE_PATH
import com.klinker.android.send_message.MmsReceivedReceiver.EXTRA_LOCATION_URL
import com.klinker.android.send_message.MmsReceivedReceiver.EXTRA_URI
import com.klinker.android.send_message.MmsReceivedReceiver.SUBSCRIPTION_ID
import com.klinker.android.send_message.SmsManagerFactory
import dev.octoshrimpy.quik.blocking.BlockingClient
import dev.octoshrimpy.quik.compat.TelephonyCompat
import dev.octoshrimpy.quik.manager.MmsDownloadManager
import dev.octoshrimpy.quik.manager.NotificationManager
import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.model.Conversation
import dev.octoshrimpy.quik.model.Message
import dev.octoshrimpy.quik.receiver.MmsReceivedReceiver
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.MessageRepository
import dev.octoshrimpy.quik.repository.SyncRepository
import dev.octoshrimpy.quik.worker.MmsDownloadWorker
import io.realm.Realm
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Android side of [DownloadCoordinator]. Every call blocks: never use it on the main thread. */
class MmsDownloadManagerImpl @Inject constructor(
    private val context: Context,
    private val syncRepo: SyncRepository,
    private val conversationRepo: ConversationRepository,
    private val messageRepo: MessageRepository,
    private val notificationManager: NotificationManager,
    private val blockingClient: BlockingClient
) : MmsDownloadManager, DownloadEffects {

    private val coordinator = DownloadCoordinator(this)

    override fun onNotification(indUri: Uri, subId: Int) =
        coordinator.onNotification(ContentUris.parseId(indUri), subId)

    override fun retryNow(messageId: Long) {
        val message = messageRepo.getUnmanagedMessage(messageId)?.takeIf { it.isMms() } ?: return
        coordinator.retry(message.contentId, message.subId)
    }

    override fun onDownloadFailed(indUri: Uri, subId: Int, attempt: Int, outcome: MmsDownloadPolicy.Outcome) =
        coordinator.onDownloadFailed(ContentUris.parseId(indUri), subId, attempt, outcome)

    override fun onDownloadStored(indContentId: Long) = coordinator.forget(indContentId)

    override fun onWatchdog(indUri: Uri, subId: Int, attempt: Int, stage: Int) =
        coordinator.onWatchdog(ContentUris.parseId(indUri), subId, attempt, stage)

    override fun row(contentId: Long): IndRow? {
        val projection = arrayOf(Mms.MESSAGE_TYPE, Mms.STATUS, Mms.EXPIRY, Mms.CONTENT_LOCATION)
        val cursor = checkNotNull(context.contentResolver.query(uriOf(contentId), projection, null, null, null)) {
            "mms provider unavailable"
        }
        return cursor.use {
            if (it.moveToFirst()) IndRow(it.getInt(0), it.getInt(1), it.getLong(2), it.getString(3).orEmpty())
            else null
        }
    }

    override fun setStatus(contentId: Long, status: Int) {
        val values = ContentValues(1).apply { put(Mms.STATUS, status) }
        context.contentResolver.update(uriOf(contentId), values, null, null)
    }

    override fun isWorkPending(contentId: Long): Boolean =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(workName(contentId)).get()
            .any { !it.state.isFinished }

    override fun schedule(contentId: Long, subId: Int, attempt: Int, stage: Int, delayMs: Long) {
        val request = OneTimeWorkRequestBuilder<MmsDownloadWorker>()
            .setInputData(
                workDataOf(
                    MmsDownloadWorker.INPUT_URI to indUriOf(contentId).toString(),
                    MmsDownloadWorker.INPUT_SUB_ID to subId,
                    MmsDownloadWorker.INPUT_ATTEMPT to attempt,
                    MmsDownloadWorker.INPUT_STAGE to stage
                )
            )
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .addTag("mms-download")
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(workName(contentId), ExistingWorkPolicy.REPLACE, request)
            .result.get() // on disk before we go on, so a dying process keeps the timer
    }

    override fun cancelWork(contentId: Long) {
        WorkManager.getInstance(context).cancelUniqueWork(workName(contentId)).result.get()
    }

    override fun requestDownload(contentId: Long, subId: Int, attempt: Int, location: String) {
        require(location.isNotEmpty()) { "no content location" }

        val file = File(context.cacheDir, "download.${UUID.randomUUID()}.dat")
        val contentUri = Uri.Builder()
            .scheme(ContentResolver.SCHEME_CONTENT)
            .authority("${context.packageName}.MmsFileProvider")
            .path(file.name)
            .build()
        // explicit: the phone process fires it, and it must arrive even if our process has died
        val result = Intent(context, MmsReceivedReceiver::class.java)
            .setData(contentUri) // unique per request
            .putExtra(EXTRA_FILE_PATH, file.path)
            .putExtra(EXTRA_LOCATION_URL, location)
            .putExtra(EXTRA_URI, indUriOf(contentId))
            .putExtra(SUBSCRIPTION_ID, subId)
            .putExtra(MmsReceivedReceiver.EXTRA_ATTEMPT, attempt)
        val pendingIntent = PendingIntent.getBroadcast(
            context, 0, result, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val configOverrides = Bundle()
        com.android.mms.MmsConfig.getHttpParams()?.takeIf { it.isNotEmpty() }
            ?.let { configOverrides.putString(SmsManager.MMS_CONFIG_HTTP_PARAMS, it) }

        SmsManagerFactory.createSmsManager(subId)
            .downloadMultimediaMessage(context, location, contentUri, configOverrides, pendingIntent)
    }

    override fun isBlocked(contentId: Long): Boolean = isBlockedSender(senderOf(contentId))

    override fun takeBadBodyCount(contentId: Long): Int? = ReceiveFailures.takeBadBody(context, contentId)

    override fun takeStorageFull(contentId: Long): Boolean = ReceiveFailures.takeStorageFull(context, contentId)

    private fun isBlockedSender(sender: String) =
        sender.isNotEmpty() && blockingClient.shouldBlock(sender).blockingGet() is BlockingClient.Action.Block

    override fun surface(contentId: Long): Long? {
        val sender = senderOf(contentId)
        if (isBlockedSender(sender)) return null

        var threadId = context.contentResolver
            .query(uriOf(contentId), arrayOf(Mms.THREAD_ID), null, null, null)
            ?.use { if (it.moveToFirst()) it.getLong(0) else null }
            ?: return null
        // a notification stored without a thread has the persister's placeholder, Long.MAX_VALUE
        if (threadId <= 0 || threadId == Long.MAX_VALUE) {
            threadId = TelephonyCompat.getOrCreateThreadId(context, sender)
            val values = ContentValues(1).apply { put(Mms.THREAD_ID, threadId) }
            context.contentResolver.update(uriOf(contentId), values, null, null)
        }

        syncRepo.syncMessage(indUriOf(contentId))
        conversationRepo.updateConversations(listOf(threadId))
        return threadId
    }

    override fun notify(threadId: Long) = notificationManager.update(threadId)

    /**
     * Removes only Realm objects. The provider thread is never touched: it may hold messages not synced yet.
     */
    override fun removePlaceholder(contentId: Long) {
        ReceiveFailures.clear(context, contentId)
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            val placeholders = realm.where(Message::class.java)
                .equalTo("type", Message.TYPE_MMS)
                .equalTo("contentId", contentId)
                .equalTo("messageType", MmsDownloadPolicy.TYPE_NOTIFICATION_IND)
                .findAll()
            val threadIds = placeholders.map { it.threadId }.distinct()
            if (threadIds.isEmpty()) return

            realm.executeTransaction { placeholders.deleteAllFromRealm() }
            conversationRepo.updateConversations(threadIds)

            realm.refresh()
            realm.executeTransaction {
                threadIds.forEach { threadId ->
                    val conversation = realm.where(Conversation::class.java).equalTo("id", threadId).findFirst()
                    val isEmpty = conversation != null &&
                        realm.where(Message::class.java).equalTo("threadId", threadId).count() == 0L &&
                        conversation.draft.isEmpty() && conversation.name.isEmpty() &&
                        !conversation.pinned && !conversation.archived && !conversation.blocked &&
                        conversation.blockingClient == null && conversation.blockReason.isNullOrEmpty()
                    if (isEmpty) conversation?.deleteFromRealm()
                }
            }
        }
    }

    override fun now(): Long = System.currentTimeMillis()

    private fun senderOf(contentId: Long): String {
        val uri = uriOf(contentId).buildUpon().appendPath("addr").build()
        return context.contentResolver.query(
            uri, arrayOf(Mms.Addr.ADDRESS, Mms.Addr.CHARSET), "${Mms.Addr.TYPE} = ${PduHeaders.FROM}", null, null
        )?.use { cursor ->
            if (!cursor.moveToFirst()) return@use null
            cursor.getString(0)?.let { EncodedStringValue(cursor.getInt(1), PduPersister.getBytes(it)).string }
        }.orEmpty()
    }

    private fun uriOf(contentId: Long): Uri = ContentUris.withAppendedId(Mms.CONTENT_URI, contentId)

    private fun indUriOf(contentId: Long): Uri = ContentUris.withAppendedId(Mms.Inbox.CONTENT_URI, contentId)

    private fun workName(contentId: Long) = "mms-download-$contentId"
}
