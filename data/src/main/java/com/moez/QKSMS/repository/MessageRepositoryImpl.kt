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
package dev.octoshrimpy.quik.repository

import dev.octoshrimpy.quik.worker.MmsSendWatchdogWorker
import dev.octoshrimpy.quik.media.MmsSendError
import dev.octoshrimpy.quik.media.MediaTypes
import dev.octoshrimpy.quik.media.MediaProblem
import dev.octoshrimpy.quik.media.MediaPrepareRequest
import dev.octoshrimpy.quik.media.MediaPrepareEvent
import dev.octoshrimpy.quik.media.MediaPreparer
import dev.octoshrimpy.quik.media.MediaException
import com.google.android.mms.MMSPart
import com.moez.QKSMS.manager.QkTransaction
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Telephony
import android.provider.Telephony.Mms
import android.provider.Telephony.Sms
import androidx.core.content.contentValuesOf
import dev.octoshrimpy.quik.common.util.extensions.now
import dev.octoshrimpy.quik.compat.TelephonyCompat
import dev.octoshrimpy.quik.extensions.anyOf
import dev.octoshrimpy.quik.extensions.insertOrUpdate
import dev.octoshrimpy.quik.extensions.isImage
import dev.octoshrimpy.quik.extensions.isVideo
import dev.octoshrimpy.quik.extensions.map
import dev.octoshrimpy.quik.manager.setWakeupAlarmWithPolicy
import dev.octoshrimpy.quik.manager.ActiveConversationManager
import dev.octoshrimpy.quik.manager.KeyManager
import dev.octoshrimpy.quik.mapper.CursorToMessage
import dev.octoshrimpy.quik.mapper.CursorToPart
import dev.octoshrimpy.quik.model.Attachment
import dev.octoshrimpy.quik.model.Conversation
import dev.octoshrimpy.quik.model.Message
import dev.octoshrimpy.quik.model.Message.Companion.TYPE_MMS
import dev.octoshrimpy.quik.model.Message.Companion.TYPE_SMS
import dev.octoshrimpy.quik.model.MmsPart
import dev.octoshrimpy.quik.reaction.ReactionLifecycle
import dev.octoshrimpy.quik.reaction.ReactionText
import dev.octoshrimpy.quik.receiver.MessageDeliveredReceiver
import dev.octoshrimpy.quik.receiver.MessageSentReceiver
import dev.octoshrimpy.quik.receiver.SendDelayedMessageReceiver
import dev.octoshrimpy.quik.receiver.SendDelayedMessageReceiver.Companion.MESSAGE_ID_EXTRA
import dev.octoshrimpy.quik.util.FileUtils
import dev.octoshrimpy.quik.util.PhoneNumberUtils
import dev.octoshrimpy.quik.util.Preferences
import dev.octoshrimpy.quik.util.sha256
import dev.octoshrimpy.quik.util.tryOrNull
import io.reactivex.Flowable
import io.reactivex.subjects.BehaviorSubject
import io.reactivex.subjects.Subject
import io.realm.Case
import io.realm.Realm
import io.realm.RealmList
import io.realm.RealmResults
import io.realm.Sort
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class MessageRepositoryImpl @Inject constructor(
    private val activeConversationManager: ActiveConversationManager,
    private val context: Context,
    private val messageIds: KeyManager,
    private val phoneNumberUtils: PhoneNumberUtils,
    private val prefs: Preferences,
    private val syncRepository: SyncRepository,
    private val reactions: EmojiReactionRepository,
    private val cursorToMessage: CursorToMessage,
    private val cursorToPart: CursorToPart,
    private val mediaPreparer: MediaPreparer,
) : MessageRepository {

    override val deduplicationProgress: Subject<MessageRepository.DeduplicationProgress> =
        BehaviorSubject.createDefault(MessageRepository.DeduplicationProgress.Idle)

    companion object {
        const val TELEPHONY_UPDATE_CHUNK_SIZE = 200
    }

    private fun getMessagesBase(threadId: Long, query: String) =
        Realm.getDefaultInstance()
            .where(Message::class.java)
            .equalTo("threadId", threadId)
            .equalTo("isEmojiReaction", false)
            .let {
                when (query.isEmpty()) {
                    true -> it
                    false -> it
                        .beginGroup()
                        .contains("body", query, Case.INSENSITIVE)
                        .or()
                        .contains("parts.text", query, Case.INSENSITIVE)
                        .endGroup()
                }
            }
            .sort("date")

    override fun getMessages(threadId: Long, query: String): RealmResults<Message> =
        getMessagesBase(threadId, query).findAllAsync()

    override fun getMessagesSync(threadId: Long, query: String): RealmResults<Message> =
        getMessagesBase(threadId, query).findAll()

    override fun getMessage(messageId: Long) =
        Realm.getDefaultInstance()
            .also { it.refresh() }
            .where(Message::class.java)
            .equalTo("id", messageId)
            .findFirst()

    override fun getUnmanagedMessage(messageId: Long) =
        Realm.getDefaultInstance().use { realm ->
            getMessage(messageId)?.let(realm::copyFromRealm)
        }

    override fun getMessages(messageIds: Collection<Long>): RealmResults<Message> =
        Realm.getDefaultInstance()
            .also { it.refresh() }
            .where(Message::class.java)
            .anyOf("id", messageIds.toLongArray())
            .findAll()

    override fun getMessageForPart(id: Long) =
        Realm.getDefaultInstance()
            .where(Message::class.java)
            .equalTo("parts.id", id)
            .findFirst()

    override fun getLastIncomingMessage(threadId: Long): RealmResults<Message> =
        Realm.getDefaultInstance()
            .where(Message::class.java)
            .equalTo("threadId", threadId)
            .beginGroup()
            .beginGroup()
            .equalTo("type", TYPE_SMS)
            .`in`("boxId", arrayOf(Sms.MESSAGE_TYPE_INBOX, Sms.MESSAGE_TYPE_ALL))
            .endGroup()
            .or()
            .beginGroup()
            .equalTo("type", TYPE_MMS)
            .`in`("boxId", arrayOf(Mms.MESSAGE_BOX_INBOX, Mms.MESSAGE_BOX_ALL))
            .endGroup()
            .endGroup()
            .sort("date", Sort.DESCENDING)
            .findAll()

    override fun getUnreadCount() =
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(Conversation::class.java)
                .equalTo("archived", false)
                .equalTo("blocked", false)
                .equalTo("lastMessage.read", false)
                .count()
        }

    override fun getPart(id: Long) =
        Realm.getDefaultInstance()
            .where(MmsPart::class.java)
            .equalTo("id", id)
            .findFirst()

    override fun getPartsForConversation(threadId: Long): RealmResults<MmsPart> =
        Realm.getDefaultInstance()
            .where(MmsPart::class.java)
            .equalTo("messages.threadId", threadId)
            .beginGroup()
            .contains("type", "image/")
            .or()
            .contains("type", "video/")
            .endGroup()
            .sort("id", Sort.DESCENDING)
            .findAllAsync()

    override fun savePart(id: Long): Uri? {
        val part = getPart(id) ?: return null

        val type = MediaTypes.resolve(part.type, part.name)
        val extension = MediaTypes.extensionFor(type)
            ?: part.name?.substringAfterLast('.', "")?.takeIf { it.matches(Regex("[A-Za-z0-9]{1,8}")) }
            ?: "bin"
        // fileDateAndTime is divided by 1000 in order to remove the extra 0's after date and time
        // This way the file name isn't so long.
        val fileDateAndTime = (part.messages?.first()?.date)?.div(1000)
        val fileName = "QUIK_${type.split("/").last()}_$fileDateAndTime.$extension"

        val values = contentValuesOf(
            MediaStore.MediaColumns.DISPLAY_NAME to fileName,
            MediaStore.MediaColumns.MIME_TYPE to type,
        )
        val isImage = type.startsWith("image/")
        val isVideo = type.startsWith("video/")

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            values.put(MediaStore.MediaColumns.IS_PENDING, 1)
            values.put(
                MediaStore.MediaColumns.RELATIVE_PATH, when {
                    isImage -> "${Environment.DIRECTORY_PICTURES}/QUIK"
                    isVideo -> "${Environment.DIRECTORY_MOVIES}/QUIK"
                    else -> "${Environment.DIRECTORY_DOWNLOADS}/QUIK"
                }
            )
        }

        val contentUri = when {
            isImage -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            isVideo -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                MediaStore.Downloads.EXTERNAL_CONTENT_URI

            else -> MediaStore.Files.getContentUri("external")
        }

        var uri: Uri? = null
        return try {
            val target = context.contentResolver.insert(contentUri, values) ?: return null
            uri = target
            Timber.v("Saving part ${part.id} to $target")

            // throws unless something was copied, so the row is removed below instead of reported as saved
            FileUtils.copyNonEmpty(
                { context.contentResolver.openInputStream(part.getUri()) },
                { context.contentResolver.openOutputStream(target) }
            )

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.update(
                    target,
                    contentValuesOf(MediaStore.MediaColumns.IS_PENDING to 0),
                    null,
                    null
                )
            }

            target
        } catch (e: Exception) {
            Timber.e(e, "saving part ${part.id} failed")
            uri?.let { tryOrNull(true) { context.contentResolver.delete(it, null, null) } }
            null
        }
    }

    override fun getUnreadUnseenMessages(threadId: Long): RealmResults<Message> =
        Realm.getDefaultInstance()
            .also { it.refresh() }
            .where(Message::class.java)
            .equalTo("seen", false)
            .equalTo("read", false)
            .equalTo("threadId", threadId)
            .sort("date")
            .findAll()

    override fun getUnreadMessages(threadId: Long): RealmResults<Message> =
        Realm.getDefaultInstance()
            .where(Message::class.java)
            .equalTo("read", false)
            .equalTo("threadId", threadId)
            .sort("date")
            .findAll()

    // marks all messages in threads as read and/or seen in the native provider
    private fun telephonyMarkSeenRead(
        seen: Boolean?,
        read: Boolean?,
        threadIds: Collection<Long>,
    ): Int {
        if (((seen == null) && (read == null)) || threadIds.isEmpty())
            return -1

        var countUpdated = 0

        // 'read' can be modified at the conversation level which updates all messages
        read?.let {
            tryOrNull(true) {
                // chunked so where clause doesn't get too long if there are many threads
                threadIds.forEach {
                    countUpdated += context.contentResolver.update(
                        ContentUris.withAppendedId(
                            Telephony.MmsSms.CONTENT_CONVERSATIONS_URI,
                            it
                        ),
                        contentValuesOf(Sms.READ to read),
                        "${Sms.READ} = ${if (read) 0 else 1}",
                        null
                    )
                }
            }
        }

        seen?.let {
            // 'seen' has to be modified at the messages level
            threadIds.chunked(TELEPHONY_UPDATE_CHUNK_SIZE).forEach {
                // chunked for smaller where clause size
                val values = contentValuesOf(Sms.SEEN to seen)
                val whereClause = "${Sms.SEEN} = ${if (seen) 0 else 1} " +
                        "and ${Sms.THREAD_ID} in (${it.joinToString(",")})"

                // sms messages
                tryOrNull(true) {
                    countUpdated += context.contentResolver.update(
                        Sms.CONTENT_URI, values, whereClause, null
                    )
                }

                // mms messages
                tryOrNull(true) {
                    countUpdated += context.contentResolver.update(
                        Mms.CONTENT_URI, values, whereClause, null
                    )
                }
            }
        }

        return countUpdated  // a mix of convo and message updates, so not overly useful. meh
    }

    override fun markAllSeen() =
        mutableSetOf<Long>().let { threadIds ->
            Realm.getDefaultInstance().use { realm ->
                realm.where(Message::class.java)
                    .equalTo("seen", false)
                    .findAll()
                    .takeIf { it.isNotEmpty() }
                    ?.let { messages ->
                        realm.executeTransaction {
                            messages.forEach {
                                it.seen = true
                                threadIds += it.threadId
                            }
                        }
                    }
            }.run {
                telephonyMarkSeenRead(true, null, threadIds)
            }
        }

    override fun markSeen(threadIds: Collection<Long>) =
        Realm.getDefaultInstance().use { realm ->
            realm.where(Message::class.java)
                .anyOf("threadId", threadIds.toLongArray())
                .equalTo("seen", false)
                .findAll()
                .let { messages ->
                    realm.executeTransaction {
                        messages.forEach { it.seen = true }
                    }
                }
        }.run {
            telephonyMarkSeenRead(true, null, threadIds)
        }

    override fun markRead(threadIds: Collection<Long>) =
        threadIds.takeIf { it.isNotEmpty() }
            ?.let {
                Realm.getDefaultInstance()?.use { realm ->
                    realm.where(Message::class.java)
                        .anyOf("threadId", threadIds.toLongArray())
                        .beginGroup()
                        .equalTo("read", false)
                        .or()
                        .equalTo("seen", false)
                        .endGroup()
                        .findAll()
                        .let { messages ->
                            realm.executeTransaction {
                                messages.forEach { it.seen = true; it.read = true }
                            }
                        }
                }.run {
                    telephonyMarkSeenRead(seen = true, read = true, threadIds = threadIds)
                }
            }
            ?: 0

    override fun markUnread(threadIds: Collection<Long>) =
        threadIds.takeIf { it.isNotEmpty() }
            ?.let {
                Realm.getDefaultInstance()?.use { realm ->
                    val conversations = realm.where(Conversation::class.java)
                        .anyOf("id", threadIds.toLongArray())
                        .equalTo("lastMessage.read", true)
                        .findAll()

                    realm.executeTransaction {
                        conversations.forEach { it.lastMessage?.read = false }
                    }
                }.run {
                    telephonyMarkSeenRead(null, false, threadIds)
                }
            }
            ?: 0

    private fun syncProviderMessage(uri: Uri, sendAsGroup: Boolean, hidden: Boolean = false): Message? {
        // if uri doesn't have valid type
        val type = when {
            uri.toString().contains(TYPE_MMS) -> TYPE_MMS
            uri.toString().contains(TYPE_SMS) -> TYPE_SMS
            else -> return null
        }

        // if uri doesn't have a valid id, fail
        val contentId = tryOrNull(false) { ContentUris.parseId(uri) } ?: return null

        val stableUri = when (type) {
            TYPE_MMS -> ContentUris.withAppendedId(Mms.CONTENT_URI, contentId)
            else -> ContentUris.withAppendedId(Sms.CONTENT_URI, contentId)
        }

        return context.contentResolver.query(
            stableUri, null, null, null, null
        )?.use { cursor ->
            // if there are no rows, return null. else, move to the first row
            if (!cursor.moveToFirst())
                return null

            cursorToMessage.map(Pair(cursor, CursorToMessage.MessageColumns(cursor))).apply {
                this.sendAsGroup = sendAsGroup
                isEmojiReaction = hidden

                if (isMms()) {
                    parts = RealmList<MmsPart>().apply {
                        addAll(
                            cursorToPart.getPartsCursor(contentId)
                                ?.map { cursorToPart.map(it) }
                                .orEmpty()
                        )
                    }
                }

                insertOrUpdate()
            }
        }
    }

    /** Prepares the attachments to fit the carrier limit and reads them completely. */
    private fun prepareParts(
        subId: Int, recipientCount: Int, body: String, attachments: Collection<Attachment>
    ): MutableList<MMSPart> {
        if (attachments.isEmpty()) return mutableListOf()

        val result = mediaPreparer
            .prepare(MediaPrepareRequest(subId, recipientCount, body, attachments.toList()))
            .blockingLast()
        val items = when (result) {
            is MediaPrepareEvent.Ready -> result.items
            is MediaPrepareEvent.Failed -> throw MediaException(result.problem)
            is MediaPrepareEvent.Progress -> throw MediaException(MediaProblem.NotCreated)
        }

        return items.map { item ->
            val bytes = try {
                context.contentResolver.openInputStream(item.uri)?.use { it.readBytes() }
            } catch (e: Exception) {
                Timber.e("prepared attachment not readable: %s", e.javaClass.simpleName)
                null
            }
            if (bytes == null || bytes.isEmpty() || bytes.size < item.sizeBytes)
                throw MediaException(MediaProblem.Unreadable)

            MMSPart().apply {
                MimeType = item.mimeType
                Name = item.fileName
                Data = bytes
            }
        }.toMutableList()
    }

    override fun sendNewMessages(
        subId: Int, toAddresses: Collection<String>, body: String,
        attachments: Collection<Attachment>, sendAsGroup: Boolean, delayMs: Int
    ): Collection<Message> {
        Timber.v("sending message(s)")

        val parts = prepareParts(subId, toAddresses.size, body, attachments)

        Timber.v("create os provider message")

        // 3 stage sending process - stage 1, create records in os provider
        val group = (sendAsGroup && (toAddresses.size > 1))
        val messageUri = try {
            QkTransaction.createMessage(
                context, subId, body, prefs.signature.get(),
                toAddresses.map(phoneNumberUtils::normalizeNumber).toTypedArray(),
                parts, group, prefs.longAsMms.get(), prefs.unicode.get()
            )
        } catch (e: Exception) {
            Timber.e(e, "create os provider message failed")
            Uri.EMPTY
        }

        if (messageUri == Uri.EMPTY)
            throw MediaException(MediaProblem.NotCreated)

        val message = try {
            syncProviderMessage(messageUri, group)
        } catch (e: Exception) {
            Timber.e(e, "sync message failed for uri $messageUri")
            null
        }
        if (message == null) {
            tryOrNull(true) { context.contentResolver.delete(messageUri, null, null) }
            throw MediaException(MediaProblem.NotCreated)
        }

        Timber.v("created message id ${message.id} from uri $messageUri")

        // from here on the message exists, so failures are shown on it instead of being thrown.
        // Watched at once: if the process dies before the hand-over it ends as failed, not "sending" for ever
        watch(message.id, delayMs + MmsSendWatchdogWorker.TIMEOUT_MS)

        if (delayMs > 0) {  // if delaying
            val sendTime = (now() + delayMs)

            tryOrNull(true) {
                // set delay time on the db message
                Realm.getDefaultInstance().use { realm ->
                    realm.executeTransaction {
                        realm.copyToRealmOrUpdate(message.apply { date = sendTime })
                    }
                }
            }

            // create alarm that will trigger sending the message
            queueDelayed(message.id, sendTime, delayMs)

            Timber.v("set ${delayMs}ms delay for message id ${message.id}")

            return listOf(message)
        }

        // send now (message will be exploded, as required, and all sent)
        return sendMessage(message)
    }

    /** The watchdog comes first: if it or the alarm can't be set, nothing is armed and the message is failed. */
    private fun queueDelayed(messageId: Long, sendTime: Long, delayMs: Int) {
        try {
            MmsSendWatchdogWorker.schedule(context, messageId, delayMs + MmsSendWatchdogWorker.TIMEOUT_MS)
            scheduleDelayedSms(messageId, sendTime)
        } catch (e: Exception) {
            Timber.e(e, "delaying message id $messageId failed")
            reportFailure(messageId, MmsSendError.CODE_BUILD_FAILED)
        }
    }

    private fun scheduleDelayedSms(messageId: Long, sendTime: Long) =
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .setWakeupAlarmWithPolicy(sendTime, getIntentForDelayedSms(messageId))

    override fun sendReaction(
        subId: Int, addresses: Collection<String>, body: String, reaction: ParsedEmojiReaction,
        targetMessageId: Long, delayMs: Int
    ): Collection<Message> {
        val group = addresses.size > 1
        val uri = QkTransaction.createMessage(
            context, subId, body, "",
            addresses.map(phoneNumberUtils::normalizeNumber).toTypedArray(),
            mutableListOf(), group, false, false
        )
        if (uri == Uri.EMPTY) {
            Timber.v("create os provider reaction message failed")
            return listOf()
        }

        // until the message is handed on, any failure removes it again; a rolled back transaction keeps the shadows
        val sendTime = now() + delayMs
        var stored: Message? = null
        val message = ReactionLifecycle.orDiscard(
            discard = { e ->
                Timber.e(e, "reaction message not created, removing it")
                discardReaction(uri, stored?.id)
            }
        ) {
            val message = checkNotNull(syncProviderMessage(uri, group, hidden = true)) { "sync failed" }
            stored = message
            // before anything else: a death from here on ends as a failed message, not "sending" for ever
            watch(message.id, delayMs + MmsSendWatchdogWorker.TIMEOUT_MS)
            applyReaction(message, reaction, targetMessageId, sendTime.takeIf { delayMs > 0 })
            message
        } ?: return listOf()

        if (delayMs > 0) {
            queueDelayed(message.id, sendTime, delayMs)
            Timber.v("set ${delayMs}ms delay for reaction message id ${message.id}")
            return listOf(message)
        }

        return sendMessage(message)
    }

    private fun applyReaction(
        message: Message, reaction: ParsedEmojiReaction, targetMessageId: Long, sendTime: Long?
    ) = Realm.getDefaultInstance().use { realm ->
        if (sendTime != null) {
            realm.executeTransaction {
                realm.copyToRealmOrUpdate(message.apply { date = sendTime })
            }
        }

        realm.executeTransaction {
            val reactionMessage = realm.where(Message::class.java).equalTo("id", message.id).findFirst()
            val target = realm.where(Message::class.java).equalTo("id", targetMessageId).findFirst()
            when {
                reactionMessage == null -> Timber.e("reaction message id ${message.id} not found")
                target != null && target.threadId == reactionMessage.threadId ->
                    reactions.applyOwnPending(reactionMessage, reaction, target, realm)
                else -> {
                    reactionMessage.isEmojiReaction = true
                    Timber.w("reaction target $targetMessageId not in thread ${reactionMessage.threadId}")
                }
            }
        }
    }

    /** Removes a reaction message that will never be sent, so that a resync can't bring it back. */
    private fun discardReaction(uri: Uri, messageId: Long?) {
        messageId?.let { id ->
            tryOrNull(true) { MmsSendWatchdogWorker.cancel(context, id) }
            tryOrNull(true) { deleteMessages(listOf(id)) }
        }
        tryOrNull(true) { context.contentResolver.delete(uri, null, null) }
    }

    // ADR-061: the guards run first, so a refused cancel leaves the alarm armed. The alarm is cancelled only once
    // the cancel is certain, and it is re-armed if settling or deleting then fails. The caller holds ReactionLock,
    // as does ActionDelayedMessage, so the alarm can't fire between the guards and the cancel.
    override fun cancelPendingReaction(reactionMessageId: Long): Boolean =
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            val message = realm.where(Message::class.java).equalTo("id", reactionMessageId).findFirst()
            if (message == null || !message.isMe() || !message.isSending() || message.date <= now())
                return@use false
            if (!isQueuedInProvider(message)) return@use false

            val sendTime = maxOf(message.date, now())
            cancelDelayedSmsAlarm(reactionMessageId)
            try {
                realm.executeTransaction {
                    reactions.settleOwn(reactionMessageId, ReactionLifecycle.Settlement.CANCELLED, realm)
                }
                deleteMessages(listOf(reactionMessageId))
                true
            } catch (e: Exception) {
                Timber.e(e, "cancel of reaction message id $reactionMessageId failed, re-arming its alarm")
                scheduleDelayedSms(reactionMessageId, sendTime)
                false
            }
        }

    override fun getLastMessageSubId(threadId: Long): Int =
        Realm.getDefaultInstance().use { realm ->
            realm.where(Message::class.java)
                .equalTo("threadId", threadId)
                .equalTo("isEmojiReaction", false)
                .sort("date", Sort.DESCENDING)
                .findFirst()
                ?.subId ?: -1
        }

    /** True while the provider row is still in the outbox/queued box, so nothing has been handed to the radio. */
    private fun isQueuedInProvider(message: Message): Boolean {
        val column = if (message.isSms()) Sms.TYPE else Mms.MESSAGE_BOX
        val box = tryOrNull(false) {
            context.contentResolver.query(message.getUri(), arrayOf(column), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else null
            }
        } ?: return false
        return if (message.isSms()) box == Sms.MESSAGE_TYPE_OUTBOX || box == Sms.MESSAGE_TYPE_QUEUED
        else box == Mms.MESSAGE_BOX_OUTBOX
    }

    override fun sendMessage(message: Message): Collection<Message> {
        val copies = try {
            explode(message)
        } catch (e: Exception) {
            Timber.e(e, "exploding message id ${message.id} failed")
            null
        }

        if (copies == null) {
            // nothing has been sent; the original is shown as failed and can be retried
            tryOrNull(true) { markSending(message.id) }
            reportFailure(message.id, MmsSendError.CODE_BUILD_FAILED)
            return listOf(message)
        }

        if (copies.isEmpty()) {
            handOver(message)
            return listOf(message)
        }

        // the original is closed before the first hand-over: from then on each copy carries its own state, so a
        // death in between can't leave a failed original whose retry would reach some recipients twice
        MmsSendWatchdogWorker.watchAllThenHandOver(
            copies,
            watch = { watch(it.id, MmsSendWatchdogWorker.TIMEOUT_MS) },
            closeOriginal = {
                tryOrNull(true) {
                    watch(message.id, MmsSendWatchdogWorker.TIMEOUT_MS)
                    markSending(message.id) // a retried original is in the failed box, which a success doesn't override
                    markSent(message.id)
                    MmsSendWatchdogWorker.cancel(context, message.id)
                }
            },
            handOver = ::handOver
        )

        return copies + message
    }

    /**
     * One stored copy of [message] per recipient; empty when it is sent as it is; null when not all copies could be
     * created and stored, in which case none is left behind.
     */
    private fun explode(message: Message): List<Message>? {
        val messageUri = message.getUri()
        val uris = QkTransaction.explodeMessage(context, messageUri, message.sendAsGroup)
        if (uris.isEmpty()) return null
        if (uris.size == 1 && uris.first() == messageUri) return emptyList()

        val copies = uris.mapNotNull { uri ->
            tryOrNull(true) { syncProviderMessage(uri, message.sendAsGroup) }
        }
        if (copies.size == uris.size) return copies

        Timber.e("sync failed for ${uris.size - copies.size} of ${uris.size} copies")
        tryOrNull(true) { deleteMessages(copies.map { it.id }) }
        uris.forEach { uri -> tryOrNull(true) { context.contentResolver.delete(uri, null, null) } }
        return null
    }

    private fun watch(messageId: Long, delayMs: Long) {
        tryOrNull(true) { MmsSendWatchdogWorker.schedule(context, messageId, delayMs) }
    }

    private fun handOver(message: Message) {
        val messageId = message.id
        try {
            MmsSendWatchdogWorker.schedule(context, messageId, MmsSendWatchdogWorker.TIMEOUT_MS)
            markSending(messageId)

            // individual message to send, send it
            val sentIntent = Intent(context, MessageSentReceiver::class.java)
                .putExtra(MessageSentReceiver.EXTRA_QUIK_MESSAGE_ID, messageId)

            val deliveryIntent =
                if (prefs.delivery.get())
                    Intent(context, MessageDeliveredReceiver::class.java)
                        .putExtra(MessageDeliveredReceiver.EXTRA_QUIK_MESSAGE_ID, messageId)
                else null

            // use values from os provider to resend the message, except subId
            val code = QkTransaction.sendMessage(context, message.getUri(), sentIntent, deliveryIntent)
            if (code != 0) reportFailure(messageId, code)
            // an SMS is only watched up to here; the radio's own result decides afterwards
            else if (message.isSms()) tryOrNull(true) { MmsSendWatchdogWorker.cancel(context, messageId) }
        } catch (e: Exception) {
            Timber.e(e, "message id $messageId not sent")
            reportFailure(messageId, MmsSendError.CODE_BUILD_FAILED)
        }
    }

    /** Failures before the radio take the same path as radio results, so the user is notified the same way. */
    private fun reportFailure(messageId: Long, code: Int) {
        tryOrNull(true) {
            context.sendBroadcast(
                Intent(context, MessageSentReceiver::class.java)
                    .putExtra(MessageSentReceiver.EXTRA_QUIK_MESSAGE_ID, messageId)
                    .putExtra(MessageSentReceiver.EXTRA_LOCAL_ERROR, code)
            )
        }
    }

    override fun sendMessage(messageId: Long) =
        getMessage(messageId)
            ?.let { message -> sendMessage(message) }
            ?: listOf()

    override fun cancelDelayedSmsAlarm(messageId: Long) =
        (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager)
            .cancel(getIntentForDelayedSms(messageId))

    private fun getIntentForDelayedSms(messageId: Long) =
        PendingIntent.getBroadcast(
            context,
            messageId.toInt(),
            Intent(context, SendDelayedMessageReceiver::class.java)
                .putExtra(MESSAGE_ID_EXTRA, messageId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    override fun insertReceivedSms(subId: Int, address: String, body: String, sentTime: Long)
    : Message {
        val threadId = TelephonyCompat.getOrCreateThreadId(context, address)

        // insert the message to the native content provider
        val values = contentValuesOf(
            Sms.ADDRESS to address,
            Sms.BODY to body,
            Sms.DATE_SENT to sentTime,
            Sms.THREAD_ID to threadId
        )

        if (prefs.canUseSubId.get())
            values.put(Sms.SUBSCRIPTION_ID, subId)

        val providerContentId = context.contentResolver.insert(Sms.Inbox.CONTENT_URI, values)
            ?.let { insertedUri -> ContentUris.parseId(insertedUri) }
            ?: 0

        // insert the message to Realm
        val message = Message().apply {
            id = messageIds.newId()

            this.address = address
            this.body = body
            this.dateSent = sentTime
            this.threadId = threadId
            this.subId = subId

            date = System.currentTimeMillis()

            contentId = providerContentId
            boxId = Sms.MESSAGE_TYPE_INBOX
            type = TYPE_SMS
            read = (activeConversationManager.getActiveConversation() == threadId)
        }

        Realm.getDefaultInstance().use { realm ->
            var managedMessage: Message? = null
            realm.executeTransaction { managedMessage = realm.copyToRealmOrUpdate(message) }

            managedMessage?.let { savedMessage ->
                val parsedReaction = reactions.parseEmojiReaction(body)
                if (parsedReaction != null) {
                    val targetMessage = reactions.findTargetMessage(
                        savedMessage.threadId,
                        parsedReaction.originalMessage,
                        realm,
                        savedMessage.date,
                    )
                    realm.executeTransaction {
                        reactions.saveEmojiReaction(
                            savedMessage,
                            parsedReaction,
                            targetMessage,
                            realm,
                        )
                    }
                }
            }
        }

        return message
    }

    override fun markAsSendingNow(messageId: Long) =
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(Message::class.java)
                .equalTo("id", messageId)
                .findFirst()
                ?.let { message ->
                    realm.executeTransaction {
                        message.date = System.currentTimeMillis()
                    }
                }
            Unit
        }

    /**
     * Marks the message as sending, in case we need to retry sending it
     */
    override fun markSending(messageId: Long) =
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            realm.where(Message::class.java)
                .equalTo("id", messageId)
                .findFirst()
                ?.let { message ->
                    // Update the message in realm
                    realm.executeTransaction {
                        message.boxId = when (message.isSms()) {
                            true -> Sms.MESSAGE_TYPE_OUTBOX
                            false -> Mms.MESSAGE_BOX_OUTBOX
                        }
                    }

                    // Update the message in the native ContentProvider
                    context.contentResolver.update(
                        message.getUri(),
                        when (message.isSms()) {
                            true -> contentValuesOf(Sms.TYPE to Sms.MESSAGE_TYPE_OUTBOX)
                            false -> contentValuesOf(Mms.MESSAGE_BOX to Mms.MESSAGE_BOX_OUTBOX)
                        },
                        null,
                        null
                    )
                }
            Unit
        }

    override fun markSent(messageId: Long) {
        Timber.v("mark message id $messageId as sent")

        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            realm.where(Message::class.java).equalTo("id", messageId).findFirst()
                ?.let { message ->
                    var sent = false
                    // checked and written in one transaction, so a failure can't slip in between
                    realm.executeTransaction {
                        val inFailedBox = message.boxId ==
                                if (message.isSms()) Sms.MESSAGE_TYPE_FAILED else Mms.MESSAGE_BOX_FAILED
                        if (!MessageSentReceiver.mayMarkSent(inFailedBox, message.errorCode))
                            return@executeTransaction

                        message.boxId = if (message.isSms()) Sms.MESSAGE_TYPE_SENT else Mms.MESSAGE_BOX_SENT
                        message.errorCode = 0

                        // Update the message in the native ContentProvider
                        context.contentResolver.update(
                            message.getUri(),
                            if (message.isSms()) contentValuesOf(Sms.TYPE to Sms.MESSAGE_TYPE_SENT)
                            else contentValuesOf(Mms.MESSAGE_BOX to Mms.MESSAGE_BOX_SENT),
                            null,
                            null
                        )
                        sent = true
                    }

                    if (sent && message.isMe()) settleSentReaction(realm, message)
                }
        }
    }

    /** A sent hidden reaction drops its shadows; a visible marker-format message is a resent reaction, parsed again. */
    private fun settleSentReaction(realm: Realm, message: Message) {
        if (message.isEmojiReaction) {
            realm.executeTransaction {
                reactions.settleOwn(message.id, ReactionLifecycle.Settlement.SENT, realm)
            }
            return
        }

        val text = message.getText(false)
        if (!ReactionText.isMarkerFormat(text)) return
        val parsedReaction = reactions.parseEmojiReaction(text) ?: return
        val targetMessage = reactions.findTargetMessage(
            message.threadId, parsedReaction.originalMessage, realm, message.date
        )
        realm.executeTransaction {
            reactions.saveEmojiReaction(message, parsedReaction, targetMessage, realm)
        }
    }

    override fun markFailed(messageId: Long, resultCode: Int): Boolean {
        val failed = markFailedInProvider(messageId, resultCode)
        if (failed) settleFailedReaction(messageId)
        return failed
    }

    /** A failed hidden reaction is shown as a normal failed bubble and its shadows are restored. */
    private fun settleFailedReaction(messageId: Long) =
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            realm.where(Message::class.java).equalTo("id", messageId).findFirst()
                ?.takeIf { it.isMe() && it.isEmojiReaction }
                ?.let { message ->
                    realm.executeTransaction {
                        reactions.settleOwn(messageId, ReactionLifecycle.Settlement.FAILED, realm)
                        message.isEmojiReaction = false
                    }
                }
        }

    private fun markFailedInProvider(messageId: Long, resultCode: Int): Boolean =
        Realm.getDefaultInstance().use { realm ->
            Timber.v("mark message id $messageId as failed. code $resultCode")

            realm.refresh()

            realm.where(Message::class.java).equalTo("id", messageId).findFirst()
                ?.let { message ->
                    var failed = false
                    // checked and written in one transaction: a success that just arrived is not overwritten
                    realm.executeTransaction {
                        if (!MessageSentReceiver.mayMarkFailed(message.isSms(), message.boxId, resultCode))
                            return@executeTransaction
                        failed = true

                        if (message.isSms()) {
                            message.boxId = Sms.MESSAGE_TYPE_FAILED
                            message.errorCode = resultCode

                            // Update the message in the native ContentProvider
                            context.contentResolver.update(
                                message.getUri(),
                                contentValuesOf(
                                    Sms.TYPE to Sms.MESSAGE_TYPE_FAILED,
                                    Sms.ERROR_CODE to resultCode,
                                ),
                                null,
                                null
                            )
                        } else {  // mms
                            message.boxId = Mms.MESSAGE_BOX_FAILED
                            message.errorCode = resultCode

                            // Update the message in the native ContentProvider
                            context.contentResolver.update(
                                message.getUri(),
                                contentValuesOf(
                                    Mms.MESSAGE_BOX to Mms.MESSAGE_BOX_FAILED
                                ),
                                null,
                                null
                            )

                            // TODO this query isn't able to find any results
                            // Need to figure out why the message isn't appearing in the PendingMessages Uri,
                            // so that we can properly assign the error type
                            context.contentResolver.update(
                                Telephony.MmsSms.PendingMessages.CONTENT_URI,
                                contentValuesOf(
                                    Telephony.MmsSms.PendingMessages.ERROR_TYPE to Telephony.MmsSms.ERR_TYPE_GENERIC_PERMANENT
                                ),
                                "${Telephony.MmsSms.PendingMessages.MSG_ID} = ?",
                                arrayOf(message.id.toString())
                            )
                        }
                    }
                    failed
            } ?: false
        }

    override fun markDelivered(messageId: Long) =
        Realm.getDefaultInstance().use { realm ->
            Timber.v("mark message id $messageId as delivered")

            realm.refresh()

            realm.where(Message::class.java)
                .equalTo("id", messageId)
                .findFirst()
                ?.let { message ->
                    // Update the message in realm
                    realm.executeTransaction {
                        message.deliveryStatus = Sms.STATUS_COMPLETE
                        message.dateSent = System.currentTimeMillis()
                        message.read = true
                    }

                    // Update the message in the native ContentProvider
                    context.contentResolver.update(
                        message.getUri(),
                        contentValuesOf(
                            Sms.STATUS to Sms.STATUS_COMPLETE,
                            Sms.DATE_SENT to System.currentTimeMillis(),
                            Sms.READ to true,
                        ),
                        null,
                        null
                    )
                }
            Unit
        }

    override fun markDeliveryFailed(messageId: Long, resultCode: Int) =
        Realm.getDefaultInstance().use { realm ->
            Timber.v("mark message id $messageId as delivery failed result code $resultCode")

            realm.refresh()

            realm.where(Message::class.java)
                .equalTo("id", messageId)
                .findFirst()
                ?.let { message ->
                    // Update the message in realm
                    realm.executeTransaction {
                        message.deliveryStatus = Sms.STATUS_FAILED
                        message.dateSent = System.currentTimeMillis()
                        message.read = true
                        message.errorCode = resultCode
                    }

                    // Update the message in the native ContentProvider
                    context.contentResolver.update(
                        message.getUri(),
                        contentValuesOf(
                            Sms.STATUS to Sms.STATUS_FAILED,
                            Sms.DATE_SENT to System.currentTimeMillis(),
                            Sms.READ to true,
                            Sms.ERROR_CODE to resultCode,
                        ),
                        null,
                        null
                    )
                }
            Unit
        }

    override fun deleteMessages(messageIds: Collection<Long>) =
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()

            realm.where(Message::class.java)
                .anyOf("id", messageIds.toLongArray())
                .findAll()
                ?.let { messages ->
                    messages.mapNotNull { message ->
                        val uri = message.getUri()
                        if (uri != Uri.EMPTY)
                            context.contentResolver.delete(uri, null, null)
                    }

                    realm.executeTransaction { messages.deleteAllFromRealm() }
                } ?: Unit
        }

    override fun getOldMessageCounts(maxAgeDays: Int) =
        Realm.getDefaultInstance().use { realm ->
            realm.where(Message::class.java)
                .lessThan(
                    "date",
                    now() - TimeUnit.DAYS.toMillis(maxAgeDays.toLong())
                )
                .findAll()
                .groupingBy { message -> message.threadId }
                .eachCount()
        }

    override fun deleteOldMessages(maxAgeDays: Int) =
        Realm.getDefaultInstance().use { realm ->
            val messages = realm.where(Message::class.java)
                .lessThan(
                    "date",
                    now() - TimeUnit.DAYS.toMillis(maxAgeDays.toLong())
                )
                .findAll()

            val uris = messages.map { it.getUri() }

            realm.executeTransaction { messages.deleteAllFromRealm() }

            uris.forEach {
                uri -> context.contentResolver.delete(uri, null, null)
            }
        }

    override fun deduplicateMessages(): Flowable<MessageRepository.DeduplicationResult> =
        Flowable.fromCallable {
            val duplicateIds = findDuplicateMessages()
            if (duplicateIds.isEmpty()) {
                MessageRepository.DeduplicationResult.NoDuplicates
            } else {
                deduplicationProgress.onNext(MessageRepository.DeduplicationProgress.Running(0, 0, true))
                deleteMessages(duplicateIds)
                MessageRepository.DeduplicationResult.Success
            }
        }
        .onErrorReturn { MessageRepository.DeduplicationResult.Failure(it) }
        .doFinally {
            deduplicationProgress.onNext(MessageRepository.DeduplicationProgress.Idle)
        }

    private fun findDuplicateMessages(): List<Long> {
        val seenSignatures = HashSet<String>()
        val duplicateIds = ArrayList<Long>()

        Realm.getDefaultInstance().use { realm ->
            val allMessages = realm.where(Message::class.java)
                .sort("id", Sort.ASCENDING)
                .findAll()

            val max = allMessages.size
            var progress = 0

            allMessages.forEach { message ->
                ++progress
                tryOrNull {
                    if (progress % 100 == 0 || progress == max) {
                        deduplicationProgress.onNext(
                            MessageRepository.DeduplicationProgress.Running(max, progress, false)
                        )
                    }
                    val signature = messageHash(message)
                    if (!seenSignatures.add(signature)) {
                        duplicateIds.add(message.id)
                    }
                }
            }
        }
        return duplicateIds
    }

    private fun messageHash(message: Message): String {
        val signatureString= buildString {
            append(message.address).append('|')
            append(message.dateSent).append('|')
            append(message.boxId).append('|')
            append(message.body).append('|')
            append(message.attachmentTypeString)
        }
        return sha256(signatureString)
    }
}
