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

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.net.Uri
import android.os.Build
import android.os.Vibrator
import android.telephony.SmsMessage
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.getSystemService
import androidx.core.net.toFile
import androidx.core.view.inputmethod.InputContentInfoCompat
import com.google.android.exoplayer2.util.MimeTypes
import com.moez.QKSMS.common.QkMediaPlayer
import com.moez.QKSMS.contentproviders.MmsPartProvider
import com.moez.QKSMS.manager.BluetoothMicManager
import com.moez.QKSMS.manager.MediaRecorderManager
import com.moez.QKSMS.manager.MediaRecorderManager.AUDIO_FILE_PREFIX
import com.moez.QKSMS.manager.MediaRecorderManager.AUDIO_FILE_SUFFIX
import com.uber.autodispose.android.lifecycle.scope
import com.uber.autodispose.autoDisposable
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.ExternalNavigator
import dev.octoshrimpy.quik.common.Navigator
import dev.octoshrimpy.quik.common.base.QkViewModel
import dev.octoshrimpy.quik.common.util.ClipboardUtils
import dev.octoshrimpy.quik.common.util.MessageDetailsFormatter
import dev.octoshrimpy.quik.common.util.extensions.makeToast
import dev.octoshrimpy.quik.common.widget.MicInputCloudView
import dev.octoshrimpy.quik.common.widget.QkContextMenuRecyclerView
import dev.octoshrimpy.quik.compat.SubscriptionManagerCompat
import dev.octoshrimpy.quik.extensions.asObservable
import dev.octoshrimpy.quik.extensions.getName
import dev.octoshrimpy.quik.feature.compose.media.HeldContent
import dev.octoshrimpy.quik.feature.compose.media.KeyboardMedia
import dev.octoshrimpy.quik.feature.compose.media.OutgoingSend
import dev.octoshrimpy.quik.manager.MmsDownloadManager
import dev.octoshrimpy.quik.manager.NotificationManager
import dev.octoshrimpy.quik.media.MediaPreparer
import dev.octoshrimpy.quik.media.MediaPrepareRequest
import dev.octoshrimpy.quik.media.MediaException
import dev.octoshrimpy.quik.media.MediaProblem
import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.extensions.isImage
import dev.octoshrimpy.quik.extensions.isSmil
import dev.octoshrimpy.quik.extensions.isText
import dev.octoshrimpy.quik.extensions.isVideo
import dev.octoshrimpy.quik.extensions.mapNotNull
import dev.octoshrimpy.quik.interactor.ActionDelayedMessage
import dev.octoshrimpy.quik.interactor.AddScheduledMessage
import dev.octoshrimpy.quik.interactor.CancelPendingReaction
import dev.octoshrimpy.quik.interactor.DeleteMessages
import dev.octoshrimpy.quik.interactor.MarkRead
import dev.octoshrimpy.quik.interactor.SendExistingMessage
import dev.octoshrimpy.quik.interactor.SaveImage
import dev.octoshrimpy.quik.interactor.SendNewMessage
import dev.octoshrimpy.quik.interactor.ToggleReaction
import dev.octoshrimpy.quik.feature.compose.reaction.ReactionFeedback
import dev.octoshrimpy.quik.feature.compose.reaction.ReactionGuard
import dev.octoshrimpy.quik.feature.compose.reaction.ReactionSendTiming
import dev.octoshrimpy.quik.model.EmojiReaction
import dev.octoshrimpy.quik.reaction.ReactionOutcome
import dev.octoshrimpy.quik.reaction.ReactionSender
import dev.octoshrimpy.quik.manager.ActiveConversationManager
import dev.octoshrimpy.quik.manager.AlarmPolicy
import dev.octoshrimpy.quik.manager.PermissionManager
import dev.octoshrimpy.quik.model.Attachment
import dev.octoshrimpy.quik.model.Conversation
import dev.octoshrimpy.quik.model.Message
import dev.octoshrimpy.quik.model.MmsPart
import dev.octoshrimpy.quik.model.Recipient
import dev.octoshrimpy.quik.model.getText
import dev.octoshrimpy.quik.repository.ContactRepository
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.MessageRepository
import dev.octoshrimpy.quik.repository.ScheduledMessageRepository
import dev.octoshrimpy.quik.util.ActiveSubscriptionObservable
import dev.octoshrimpy.quik.util.FileUtils
import dev.octoshrimpy.quik.util.PhoneNumberUtils
import dev.octoshrimpy.quik.util.Preferences
import dev.octoshrimpy.quik.extensions.getResourceBytes
import dev.octoshrimpy.quik.util.Constants.Companion.DELAY_CANCELLED_CACHED_ATTACHMENTS_FILE_PREFIX
import dev.octoshrimpy.quik.util.Constants.Companion.SAVED_MESSAGE_TEXT_FILE_PREFIX
import dev.octoshrimpy.quik.util.tryOrNull
import io.reactivex.Observable
import io.reactivex.Single
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.rxkotlin.Observables
import io.reactivex.rxkotlin.plusAssign
import io.reactivex.rxkotlin.withLatestFrom
import io.reactivex.schedulers.Schedulers
import io.reactivex.subjects.BehaviorSubject
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import io.realm.Realm
import timber.log.Timber
import java.io.File
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Named

private const val SHARED_TEXT_CACHE_DIR = "messages_text"

class ComposeViewModel @Inject constructor(
    @Named("query") private val query: String,
    @Named("threadId") private val threadId: Long,
    @Named("addresses") private val addresses: List<String>,
    @Named("text") private val sharedText: String,
    @Named("attachments") val sharedAttachments: List<Attachment>,
    @Named("mode") private val mode: String,
    @Named("subscriptionId") val sharedSubscriptionId: Int,
    @Named("sendAsGroup") val sharedSendAsGroup: Boolean?,
    @Named("scheduleDateTime") val sharedScheduledDateTime: Long,
    private val contactRepo: ContactRepository,
    private val context: Context,
    private val activeConversationManager: ActiveConversationManager,
    private val addScheduledMessage: AddScheduledMessage,
    private val actionDelayedMessage: ActionDelayedMessage,
    private val conversationRepo: ConversationRepository,
    private val deleteMessages: DeleteMessages,
    private val markRead: MarkRead,
    private val messageDetailsFormatter: MessageDetailsFormatter,
    private val messageRepo: MessageRepository,
    private val scheduledMessageRepo: ScheduledMessageRepository,
    private val navigator: Navigator,
    private val externalNavigator: ExternalNavigator,
    private val permissionManager: PermissionManager,
    private val phoneNumberUtils: PhoneNumberUtils,
    private val prefs: Preferences,
    private val sendExistingMessage: SendExistingMessage,
    private val sendNewMessage: SendNewMessage,
    private val subscriptionManager: SubscriptionManagerCompat,
    private val saveImage: SaveImage,
    private val toggleReaction: ToggleReaction,
    private val cancelPendingReaction: CancelPendingReaction,
    private val mediaPreparer: MediaPreparer,
    private val downloads: MmsDownloadManager,
    private val notificationManager: NotificationManager,
) : QkViewModel<ComposeView, ComposeState>(ComposeState(
        editingMode = threadId == 0L && addresses.isEmpty(),
        threadId = threadId,
        query = query)
) {
    private class ReactionResult(val messageId: Long, val outcome: ReactionOutcome, val clearSelection: Boolean)

    /** What the current view still has to do once a send or an attach has ended. */
    private sealed class ComposerEvent {
        class Sent(val scheduled: Boolean, val draft: String) : ComposerEvent()
        class Draft(val text: String) : ComposerEvent()
        class Problem(val problem: MediaProblem) : ComposerEvent()
    }

    private val reactionResults: Subject<ReactionResult> = PublishSubject.create()
    private val composerEvents: Subject<ComposerEvent> = PublishSubject.create()
    private val send = OutgoingSend { progress, storing -> newState { copy(preparing = progress, storing = storing) } }
    private var cleared = false
    private var pendingSharedText = sharedText

    private val held = HeldContent<Attachment>()
    private val cancelling = HashSet<Long>()
    private var keyboardCopies = 0
    private var composer: ComposeView? = null
    private var composerText = ""
    private var visible = false
    private var closing = false
    private val chipsReducer: Subject<(List<Recipient>) -> List<Recipient>> = PublishSubject.create()
    private val conversation: Subject<Conversation> = BehaviorSubject.create()
    private val messages: Subject<List<Message>> = BehaviorSubject.create()
    private val selectedChips: Subject<List<Recipient>> = BehaviorSubject.createDefault(listOf())
    private val searchResults: Subject<List<Message>> = BehaviorSubject.create()
    private val searchSelection: Subject<Long> = BehaviorSubject.createDefault(-1)

    private var shouldShowContacts = threadId == 0L && addresses.isEmpty()

    private var bluetoothMicManager: BluetoothMicManager? = null

    init {
        // set shared subscription into state if set
        subscriptionManager.activeSubscriptionInfoList.firstOrNull {
            it.subscriptionId == sharedSubscriptionId
        }?.let { newState { copy(subscription = it)} }

        // set shared scheduled datetime into state if set
        if (sharedScheduledDateTime != 0L)
            newState { copy (scheduled = sharedScheduledDateTime) }

        // set shared sendAsGroup into state if set
        if (sharedSendAsGroup != null)
            newState { copy(sendAsGroup = sharedSendAsGroup) }

        // set shared attachments into state
        newState { copy(attachments = sharedAttachments) }

        val initialConversation = threadId.takeIf { it != 0L }
            ?.let(::watchConversation)
            ?: Observable.empty()

        val selectedConversation = selectedChips
            .skipWhile { recipients -> recipients.isEmpty() }
            .map { recipients -> recipients.map { it.address } }
            .distinctUntilChanged()
            .doOnNext { newState { copy(loading = true) } }
            .observeOn(Schedulers.io())  // background thread for possible long telephony running
            .doOnNext { addresses -> conversationRepo.getOrCreateConversation(addresses) }
            .observeOn(AndroidSchedulers.mainThread())
            .switchMap { addresses ->
                // monitors convos and triggers when wanted convo is present
                conversationRepo.getConversations(false)
                    .asObservable()
                    .filter { conversations -> conversations.isLoaded && conversations.isValid}
                    .mapNotNull { conversationRepo.getConversation(addresses) }
                    .doOnNext { newState { copy(loading = false) } }
            }
            .doOnError { e ->
                Timber.e(e, "Error while resolving conversation")
                newState { copy(loading = false) }
            }


        // Merges two potential conversation sources (constructor threadId and contact selection)
        // into a single stream of conversations. If the conversation was deleted, notify the
        // activity to shut down
        disposables += selectedConversation
            .mergeWith(initialConversation)
            .filter { it.isLoaded }
            .filter { conversation ->
                conversation.isValid.also { if (!it) newState { copy(hasError = true) } }
            }
            .subscribe(conversation::onNext, ::streamFailed)

        if (addresses.isNotEmpty())
            selectedChips.onNext(addresses.map { address -> Recipient(address = address) })

        disposables += chipsReducer
                .scan(listOf<Recipient>()) { previousState, reducer -> reducer(previousState) }
                .doOnNext { chips -> newState { copy(selectedChips = chips) } }
                .skipUntil(state.filter { state -> state.editingMode })
                .takeUntil(state.filter { state -> !state.editingMode })
                .subscribe(selectedChips::onNext)

        // update state sendAsGroup when conversation sendAsGroup value changes
        disposables += conversation
            .map { conversation -> conversation.sendAsGroup }
            .distinctUntilChanged()
            .doOnNext { sendAsGroup -> newState { copy(sendAsGroup = sendAsGroup) } }
            .subscribe()

        // update recipient count whenever conversation changes
        disposables += conversation
            .observeOn(Schedulers.io())
            .distinctUntilChanged()
            .doOnNext { conversation ->
                newState { copy (recipientCount = conversation.recipients.size) }
            }
            .subscribe()

        // When the conversation changes, mark read, and update the recipientId and the messages for the adapter
        disposables += conversation
                .distinctUntilChanged { conversation -> conversation.id }
                .observeOn(AndroidSchedulers.mainThread())
                .map { conversation ->
                    val messages = messageRepo.getMessages(conversation.id)
                    newState { copy(threadId = conversation.id, messages = Pair(conversation, messages)) }
                    messages
                }
                .switchMap { messages -> messages.asObservable() }
                .subscribe(messages::onNext, ::streamFailed)

        disposables += conversation
                .map { conversation -> conversation.getTitle() }
                .distinctUntilChanged()
                .subscribe { title -> newState { copy(conversationtitle = title) } }

        disposables += conversation
                .map { conversation -> conversation.id }
                .distinctUntilChanged()
                .withLatestFrom(state) { id, state -> messageRepo.getMessages(id, state.query) }
                .switchMap { messages -> messages.asObservable() }
                .takeUntil(state.map { it.query }.filter { it.isEmpty() })
                .filter { messages -> messages.isLoaded }
                .filter { messages -> messages.isValid }
                .subscribe(searchResults::onNext, ::streamFailed)

        // on conversation change/init, work out how many non-me participants of the conversation
        // have a valid address (subscriber number) for replying/sending to
        disposables += conversation
            .distinctUntilChanged { conversation -> conversation.id }
            .observeOn(AndroidSchedulers.mainThread())
            .map { conversation ->
                var possibleNumbers = 0
                conversation.recipients.forEach { recipient ->
                    if (phoneNumberUtils.isPossibleNumber(recipient.address))
                        ++possibleNumbers
                }
                possibleNumbers
            }
            .subscribe { validRecipientNumbers ->
                newState { copy(validRecipientNumbers = validRecipientNumbers) }
            }

        disposables += Observables.combineLatest(searchSelection, searchResults) { selected, messages ->
            if (selected == -1L) {
                messages.lastOrNull()?.let { message -> searchSelection.onNext(message.id) }
            } else {
                val position = messages.indexOfFirst { it.id == selected } + 1
                newState { copy(searchSelectionPosition = position, searchResults = messages.size) }
            }
        }.subscribe()

        val latestSubId = messages
                .map { messages -> messages.lastOrNull()?.subId ?: -1 }
                .distinctUntilChanged()

        val subscriptions = ActiveSubscriptionObservable(subscriptionManager)
        disposables += Observables.combineLatest(latestSubId, subscriptions) { subId, subs ->
            val sub = if (subs.size > 1) subs.firstOrNull { it.subscriptionId == subId } ?: subs[0] else null
            newState { copy(subscription = sub) }
        }.subscribe()

        // checks if there are any scheduled messages in convo
        disposables += conversation
            .distinctUntilChanged { conversation -> conversation.id }
            .observeOn(AndroidSchedulers.mainThread())
            .switchMap { conversation ->
                scheduledMessageRepo
                    .getScheduledMessagesForConversation(conversation.id)
                    .asFlowable()
                    .toObservable()
            }
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe({ liveResults ->
                val hasAny = liveResults.isNotEmpty()
                newState { copy(hasScheduledMessages = hasAny) }
            }, ::streamFailed)

        // actions
        if (mode == "scheduling")
            newState { copy(scheduling = true) }
    }

    /**
     * The conversation as unmanaged copies. A resync deletes and re-creates the row in one transaction:
     * the query follows the new row, where a single object would be invalid for good. An empty result
     * means the conversation is really gone.
     */
    private fun watchConversation(id: Long): Observable<Conversation> =
        conversationRepo.getConversations(id)
            .asObservable()
            .filter { it.isLoaded && it.isValid }
            .doOnNext { if (it.isEmpty()) newState { copy(hasError = true) } }
            .mapNotNull { results -> results.firstOrNull() }
            .map { row -> Realm.getDefaultInstance().use { it.copyFromRealm(row) } }

    private fun streamFailed(error: Throwable) {
        Timber.e("conversation stream failed: ${error.javaClass.simpleName}") // log-ok: exception class name only
    }

    @SuppressLint("StringFormatInvalid")
    override fun bindView(view: ComposeView) {
        super.bindView(view)
        composer = view

        view.textChangedIntent
            .autoDisposable(view.scope())
            .subscribe { composerText = it.toString() }

        view.activityVisibleIntent
            .autoDisposable(view.scope())
            .subscribe { visible = it }

        val sharing = (sharedText.isNotEmpty() || sharedAttachments.isNotEmpty())
        if (shouldShowContacts) {
            shouldShowContacts = false
            view.showContacts(sharing, selectedChips.blockingFirst())
        }

        view.chipsSelectedIntent
                .withLatestFrom(selectedChips) { hashmap, chips ->
                    // If there's no contacts already selected, and the user cancelled the contact
                    // selection, close the activity
                    if (hashmap.isEmpty() && chips.isEmpty()) {
                        newState { copy(hasError = true) }
                    }
                    // Filter out any numbers that are already selected
                    hashmap.filter { (address) ->
                        chips.none { recipient -> phoneNumberUtils.compare(address, recipient.address) }
                    }
                }
                .filter { hashmap -> hashmap.isNotEmpty() }
                .map { hashmap ->
                    hashmap.map { (address, lookupKey) ->
                        conversationRepo.getRecipients()
                                .asSequence()
                                .filter { recipient -> recipient.contact?.lookupKey == lookupKey }
                                .firstOrNull { recipient -> phoneNumberUtils.compare(recipient.address, address) }
                                ?: Recipient(
                                        address = address,
                                        contact = lookupKey?.let(contactRepo::getUnmanagedContact))
                    }
                }
                .autoDisposable(view.scope())
                .subscribe { chips ->
                    chipsReducer.onNext { list -> list + chips }
                    view.showKeyboard()
                }

        // Set the contact suggestions list to visible when the add button is pressed
        view.optionsItemIntent
                .filter { it == R.id.add && !send.locked }
                .withLatestFrom(selectedChips) { _, chips ->
                    newState { copy(saveDraft = false) }  // do not save draft on next activity invisibility
                    view.showContacts(sharing, chips)
                }
                .autoDisposable(view.scope())
                .subscribe()

        // Update the list of selected contacts when a new contact is selected or an existing one is deselected
        view.chipDeletedIntent
                .filter { !send.locked }
                .autoDisposable(view.scope())
                .subscribe { contact ->
                    chipsReducer.onNext { contacts ->
                        val result = contacts.filterNot { it == contact }
                        if (result.isEmpty()) {
                            view.showContacts(sharing, result)
                        }
                        result
                    }
                }

        // When the menu is loaded, trigger a new state so that the menu options can be rendered correctly
        view.menuReadyIntent
                .autoDisposable(view.scope())
                .subscribe { newState { copy() } }

        // Show scheduled messages
        view.optionsItemIntent
            .filter {it == R.id.viewScheduledMessages}
            .withLatestFrom(state, conversation)
            .autoDisposable(view.scope())
            .subscribe { (_, _, conversation) ->
                navigator.showScheduled(conversation.id)
            }

        // toggle select all / select none
        view.optionsItemIntent
            .filter { it == R.id.select_all }
            .autoDisposable(view.scope())
            .subscribe { view.toggleSelectAll() }

        // Open the phone dialer if the call button is clicked
        view.optionsItemIntent
            .filter { it == R.id.call }
            .withLatestFrom(state, conversation)
            .mapNotNull { (_, state, conversation) ->
                state.messages?.second?.lastOrNull { !it.isMe() }?.address // most recent non-me msg address
                    ?: conversation.recipients.firstOrNull()?.address  // first recipient in convo
            }
            .autoDisposable(view.scope())
            .subscribe { externalNavigator.makePhoneCall(it) }

        // Open the conversation settings if info button is clicked
        view.optionsItemIntent
                .filter { it == R.id.info }
                .withLatestFrom(conversation) { _, conversation -> conversation }
                .autoDisposable(view.scope())
                .subscribe { conversation -> navigator.showConversationInfo(conversation.id) }

        // Copy the message contents
        view.optionsItemIntent
                .filter { it == R.id.copy }
                .withLatestFrom(view.messagesSelectedIntent) { _, messageIds ->
                    ClipboardUtils.copy(
                        context,
                        messageIds
                            .mapNotNull(messageRepo::getMessage)
                            .sortedBy { it.date }
                            .getText()
                    )
                }
                .autoDisposable(view.scope())
                .subscribe { view.clearSelection() }

        // share the message text contents
        view.optionsItemIntent
            .filter { it == R.id.share }
            .observeOn(Schedulers.io())
            .withLatestFrom(view.messagesSelectedIntent) { _, messageIds -> messageIds }
            .mapNotNull { messageIds ->
                // shared text files live in their own cache folder; older ones are deleted on each share
                File(context.cacheDir, SHARED_TEXT_CACHE_DIR).listFiles()?.forEach { it.delete() }

                val filename = "$SHARED_TEXT_CACHE_DIR/$SAVED_MESSAGE_TEXT_FILE_PREFIX${
                    SimpleDateFormat(
                        "yyyy-MM-dd-HH-mm-ss",
                        Locale.getDefault()
                    ).format(System.currentTimeMillis())}.txt"

                val mimeType = "${MimeTypes.BASE_TYPE_TEXT}/plain"

                // save all messages text to a file in cache
                val (uri, e) = FileUtils.createAndWrite(
                        context,
                        FileUtils.Location.Cache,
                        filename,
                        mimeType,
                        messageIds
                            .mapNotNull(messageRepo::getMessage)
                            .sortedBy { it.date }
                            .getText()
                            .toByteArray()
                    )

                if (e is Exception)
                    Pair(filename, e)
                else {
                    // share file from cache
                    navigator.viewFile(
                        FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.messagesText",
                            uri.toFile()
                        ),
                        mimeType
                    )

                    Pair(filename, null)
                }
            }
            .observeOn(AndroidSchedulers.mainThread())
            .map { (filename, e) ->
                if (e is Exception)
                    Toast.makeText(
                        context,
                        context.getString(R.string.messages_text_share_file_error),
                        Toast.LENGTH_LONG
                    ).show().also {
                        Timber.e(e, "Error writing to messages text cache file")
                    }
                else
                    Timber.d("Created and shared messages text file")
            }
            .autoDisposable(view.scope())
            .subscribe { view.clearSelection() }

        // Show the message details
        view.optionsItemIntent
                .filter { it == R.id.details }
                .withLatestFrom(view.messagesSelectedIntent) { _, messages -> messages }
                .mapNotNull { messages -> messages.firstOrNull().also { view.clearSelection() } }
                .mapNotNull(messageRepo::getMessage)
                .map(messageDetailsFormatter::format)
                .autoDisposable(view.scope())
                .subscribe { view.showDetails(it) }

        // Show the delete message dialog if one or more messages selected
        view.optionsItemIntent
            .filter { it == R.id.delete }
            .withLatestFrom(view.messagesSelectedIntent) { _, selectedMessages -> selectedMessages }
            .filter { permissionManager.isDefaultSms().also { if (!it) view.requestDefaultSms() } }
            .autoDisposable(view.scope())
            .subscribe { view.showDeleteDialog(it) }

        // show the clear current message dialog if no messages selected
        view.optionsItemIntent
            .filter { it == R.id.delete }
            .withLatestFrom(state) { _, state -> state }
            .filter { it.selectedMessages == 0 }
            .autoDisposable(view.scope())
            .subscribe { view.showClearCurrentMessageDialog() }

        // Forward the message
        view.optionsItemIntent
            .filter { it == R.id.forward }
            .withLatestFrom(view.messagesSelectedIntent) { _, messages ->
                messages?.firstOrNull()?.let { messageRepo.getMessage(it) }?.let { message ->
                    navigator.showCompose(
                        message.getText(),
                        message.parts.filter { !it.isSmil() }.mapNotNull { it.getUri() }
                    )
                }
            }
            .autoDisposable(view.scope())
            .subscribe { view.clearSelection() }

        // expand message to show additional info
        view.optionsItemIntent
            .filter { it == R.id.show_status }
            .withLatestFrom(view.messagesSelectedIntent) { _, messages -> messages }
            .autoDisposable(view.scope())
            .subscribe { messageIds ->
                view.expandMessages(messageIds, true)
                view.clearSelection()
            }

        // Show the previous search result
        view.optionsItemIntent
                .filter { it == R.id.previous }
                .withLatestFrom(searchSelection, searchResults) { _, selection, messages ->
                    val currentPosition = messages.indexOfFirst { it.id == selection }
                    if (currentPosition <= 0L) messages.lastOrNull()?.id ?: -1
                    else messages.getOrNull(currentPosition - 1)?.id ?: -1
                }
                .filter { id -> id != -1L }
                .autoDisposable(view.scope())
                .subscribe(searchSelection)

        // Show the next search result
        view.optionsItemIntent
                .filter { it == R.id.next }
                .withLatestFrom(searchSelection, searchResults) { _, selection, messages ->
                    val currentPosition = messages.indexOfFirst { it.id == selection }
                    if (currentPosition >= messages.size - 1) messages.firstOrNull()?.id ?: -1
                    else messages.getOrNull(currentPosition + 1)?.id ?: -1
                }
                .filter { id -> id != -1L }
                .autoDisposable(view.scope())
                .subscribe(searchSelection)

        // Clear the search
        view.optionsItemIntent
                .filter { it == R.id.clear }
                .autoDisposable(view.scope())
                .subscribe { newState { copy(query = "", searchSelectionId = -1) } }

        // message part context menu item selected - save
        view.contextItemIntent
            .filter { it.itemId == R.id.save }
            .filter { permissionManager.hasStorage().also { if (!it) view.requestStoragePermission() } }
            .autoDisposable(view.scope())
            .subscribe {
                val menuInfo = it.menuInfo as QkContextMenuRecyclerView.ContextMenuInfo<Long, MmsPart>
                if (menuInfo.viewHolderValue != null)
                    saveImage.executeWithResult(
                        menuInfo.viewHolderValue.id,
                        { context.makeToast(R.string.gallery_toast_saved) },
                        { context.makeToast(R.string.comfy_media_save_failed) }
                    )
            }

        // message part context menu item selected - share
        view.contextItemIntent
            .filter { it.itemId == R.id.share }
            .autoDisposable(view.scope())
            .subscribe {
                val menuInfo = it.menuInfo as QkContextMenuRecyclerView.ContextMenuInfo<Long, MmsPart>
                if (menuInfo.viewHolderValue != null)
                    navigator.shareFile(
                        MmsPartProvider().getUriForMmsPartId(
                            context, menuInfo.viewHolderValue.id,
                            menuInfo.viewHolderValue.getBestFilename()),
                        menuInfo.viewHolderValue.type
                    )
            }

        // message part context menu item selected - forward
        view.contextItemIntent
            .filter { it.itemId == R.id.forward }
            .autoDisposable(view.scope())
            .subscribe {
                val menuInfo = it.menuInfo as QkContextMenuRecyclerView.ContextMenuInfo<Long, MmsPart>
                if (menuInfo.viewHolderValue != null)
                    navigator.showCompose("", listOf(menuInfo.viewHolderValue.getUri()))
            }

        // message part context menu item selected - open externally
        view.contextItemIntent
            .filter { it.itemId == R.id.openExternally }
            .autoDisposable(view.scope())
            .subscribe {
                val menuInfo = it.menuInfo as QkContextMenuRecyclerView.ContextMenuInfo<Long, MmsPart>
                if (menuInfo.viewHolderValue != null)
                    navigator.viewFile(
                        MmsPartProvider().getUriForMmsPartId(
                            context, menuInfo.viewHolderValue.id,
                            menuInfo.viewHolderValue.getBestFilename()),
                        menuInfo.viewHolderValue.type
                    )
            }

        // toggle the group sending mode and update the conversation saved value
        view.sendAsGroupIntent
            .withLatestFrom(state) { _, state -> !state.sendAsGroup }
            .doOnNext { newSendAsGroup -> newState { copy(sendAsGroup = newSendAsGroup) } }
            .observeOn(Schedulers.io())
            .withLatestFrom(conversation) { newSendAsGroup, conversation ->
                conversationRepo.updateSendAsGroup(conversation.id, newSendAsGroup)
                Unit
            }
            .autoDisposable(view.scope())
            .subscribe()

        // Scroll to search position
        searchSelection
                .filter { id -> id != -1L }
                .doOnNext { id -> newState { copy(searchSelectionId = id) } }
                .autoDisposable(view.scope())
                .subscribe(view::scrollToMessage)

        // Theme changes
        prefs.keyChanges
                .filter { key -> key.contains("theme") }
                .doOnNext { view.themeChanged() }
                .autoDisposable(view.scope())
                .subscribe()

        // Media attachment clicks
        view.messagePartClickIntent
                .mapNotNull(messageRepo::getPart)
                .filter { part -> part.isImage() || part.isVideo() }
                .autoDisposable(view.scope())
                .subscribe { part -> navigator.showMedia(part.id) }

        // Non-media attachment clicks
        view.messagePartClickIntent
                .mapNotNull(messageRepo::getPart)
                .filter { part -> !part.isImage() && !part.isVideo() }
                .autoDisposable(view.scope())
                .subscribe {
                    navigator.viewFile(
                        MmsPartProvider().getUriForMmsPartId(context, it.id, it.getBestFilename()),
                        it.type
                    )
                }

        // Update the State when the message selected count changes
        view.messagesSelectedIntent
                .map { selectedMessageIds ->
                    val selected = selectedMessageIds.mapNotNull(messageRepo::getMessage)
                    Triple(
                        selectedMessageIds.size,
                        selected.any { it.hasNonWhitespaceText() },
                        selected.any { it.mediaDownloadState() != MmsDownloadPolicy.State.NONE }
                    )
                }
                .autoDisposable(view.scope())
                .subscribe {
                    newState {
                        copy(
                            selectedMessages = it.first,
                            selectedMessagesHaveText = it.second,
                            selectedMessagesHaveDownload = it.third,
                            editingMode = false
                        )
                    }
                }

        // cancel sending a delayed message, whatever the composer is doing
        view.cancelDelayedIntent
            .filter { cancelling.add(it) }
            .autoDisposable(view.scope())
            .subscribe(::cancelDelayed)

        // send a delayed message now
        view.sendDelayedNowIntent
            .autoDisposable(view.scope())
            .subscribe { messageId ->
                actionDelayedMessage.execute(
                    ActionDelayedMessage.Params(messageId, ActionDelayedMessage.Action.Send)
                )
            }

        // resend a failed message
        view.resendIntent
            .mapNotNull(messageRepo::getMessage)
            .filter { message -> message.isFailedMessage() }
            .doOnNext { message -> sendExistingMessage.execute(message.id) }
            .autoDisposable(view.scope())
            .subscribe()

        // retry a failed media download
        view.downloadRetryIntent
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { messageId ->
                try {
                    downloads.retryNow(messageId)
                } catch (e: Exception) {
                    Timber.w("download retry failed: ${e.javaClass.simpleName}") // log-ok: exception class name only
                }
            }

        // Show the message details
        view.messageLinkAskIntent
            .autoDisposable(view.scope())
            .subscribe { view.showMessageLinkAskDialog(it) }

        // Show reaction details popup (displayed rows only; shadows are never shown)
        view.reactionClickIntent
            .mapNotNull { messageId -> messageRepo.getMessage(messageId) }
            .withLatestFrom(conversation) { message, conv ->
                message.emojiReactions
                    .filter { reaction -> ReactionSender.isDisplayed(reaction.senderAddress) }
                    .map { reaction ->
                        val contactName = when (reaction.senderAddress) {
                            EmojiReaction.SELF_ADDRESS -> context.getString(R.string.comfy_reactions_you)
                            else -> conv.recipients
                                .firstOrNull { recipient ->
                                    phoneNumberUtils.compare(recipient.address, reaction.senderAddress)
                                }
                                ?.getDisplayName()
                                ?: reaction.senderAddress
                        }
                        "${reaction.emoji} $contactName"
                    }
            }
            .autoDisposable(view.scope())
            .subscribe { reactions -> view.showReactionsDialog(reactions) }

        // Send, change or remove a reaction; the decision is made in ToggleReaction. The toggle runs on a
        // worker that outlives the view (a rotation must not interrupt it); the result comes back via reactionResults
        view.reactionIntent
            .observeOn(AndroidSchedulers.mainThread())
            .filter {
                when {
                    !permissionManager.isDefaultSms() -> false.also { view.requestDefaultSms() }
                    !permissionManager.hasSendSms() -> false.also { view.requestSmsPermission() }
                    else -> true
                }
            }
            .withLatestFrom(state, conversation) { tap, state, conversation -> Triple(tap, state, conversation) }
            .autoDisposable(view.scope())
            .subscribe({ (tap, state, conversation) ->
                val delay = ReactionSendTiming.delayMs(
                    prefs.sendDelay.get(),
                    AlarmPolicy.choose(Build.VERSION.SDK_INT, permissionManager.hasExactAlarms())
                )
                val conversationId = conversation.id
                val stateSubId = state.subscription?.subscriptionId
                val sendAsGroup = state.sendAsGroup

                Schedulers.io().scheduleDirect {
                    val outcome = ReactionGuard.run {
                        toggleReaction.run(
                            ToggleReaction.Params(
                                conversationId,
                                tap.messageId,
                                tap.emoji,
                                stateSubId,
                                subscriptionManager.activeSubscriptionInfoList?.map { it.subscriptionId }
                                    ?: emptyList(),
                                sendAsGroup,
                                delay
                            )
                        )
                    }
                    reactionResults.onNext(ReactionResult(tap.messageId, outcome, true))
                }
            }, { Timber.w("reaction intent failed") })

        // Undo a pending reaction (same: not tied to the view's lifetime)
        view.reactionUndoIntent
            .autoDisposable(view.scope())
            .subscribe({ messageId ->
                Schedulers.io().scheduleDirect {
                    val outcome = ReactionGuard.run {
                        cancelPendingReaction.run(CancelPendingReaction.Params(messageId))
                    }
                    reactionResults.onNext(ReactionResult(messageId, outcome, false))
                }
            }, { Timber.w("reaction undo failed") })

        reactionResults
            .observeOn(AndroidSchedulers.mainThread())
            .autoDisposable(view.scope())
            .subscribe({ result ->
                if (result.clearSelection) view.clearSelection()
                view.showReactionFeedback(
                    ReactionFeedback.of(result.outcome),
                    result.messageId,
                    (result.outcome as? ReactionOutcome.Sent)?.delayMs ?: 0
                )
            }, { Timber.w("reaction feedback failed") })

        // Set the current conversation
        Observables
                .combineLatest(
                        view.activityVisibleIntent.distinctUntilChanged(),
                        conversation.mapNotNull { conversation ->
                            conversation.takeIf { it.isValid }?.id
                        }.distinctUntilChanged())
                { visible, threadId ->
                    when (visible) {
                        true -> {
                            activeConversationManager.setActiveConversation(threadId)
                            markRead.execute(listOf(threadId))
                        }

                        false -> activeConversationManager.setActiveConversation(null)
                    }
                }
                .autoDisposable(view.scope())
                .subscribe()

        // Save draft when the activity goes into the background
        view.activityVisibleIntent
                // while storing, a draft could outlive the message that was sent
                .filter { visible -> !visible && !send.storing }
                .withLatestFrom(conversation) { _, conversation -> conversation }
                .mapNotNull { conversation -> conversation.takeIf { it.isValid }?.id }
                .observeOn(Schedulers.io())
                .withLatestFrom(view.textChangedIntent, state) { threadId, draftText, state ->
                    if (state.saveDraft)
                        conversationRepo.saveDraft(
                            threadId,
                            if (draftText.isNotBlank()) draftText.toString()
                            else ""
                        )

                    newState { copy(saveDraft = true) }
                }
                .autoDisposable(view.scope())
                .subscribe()

        // Open the attachment options
        view.attachIntent
                .autoDisposable(view.scope())
                .subscribe { newState { copy(attaching = !attaching) } }

        // Attach a photo from camera
        view.cameraIntent
                .autoDisposable(view.scope())
                .subscribe {
                    newState { copy(attaching = false) }
                    view.requestCamera()
                }

        // pick a photo or video from image provider apps
        view.attachImageFileIntent
            .doOnNext { newState { copy(attaching = false) } }
            .autoDisposable(view.scope())
            .subscribe { view.requestGallery() }

        // pick any file from any provider apps
        view.attachAnyFileIntent
            .doOnNext { newState { copy(attaching = false) } }
            .autoDisposable(view.scope())
            .subscribe { view.requestFilePicker() }

        // Choose a time to schedule the message
        view.scheduleIntent
            .doOnNext { newState { copy(attaching = false) } }
            .autoDisposable(view.scope())
            .subscribe { view.requestDatePicker() }

        view.scheduleAction
            .take(1)
            .doOnNext{ newState { copy(scheduling = false) } }
            .autoDisposable(view.scope())
            .subscribe { view.requestDatePicker() }

        // an attachment was picked by the user
        view.attachAnyFileSelectedIntent.map { uri -> Attachment(context, uri) }
            .autoDisposable(view.scope())
            .subscribe {
                newState { copy(attachments = attachments + it, attaching = false) }
            }

        view.inputContentIntent
            .autoDisposable(view.scope())
            .subscribe(::attachKeyboardContent)

        // Set the scheduled time
        view.scheduleSelectedIntent
                .filter { scheduled ->
                    (scheduled > System.currentTimeMillis()).also { future ->
                        if (!future) context.makeToast(R.string.compose_scheduled_future)
                    }
                }
                .autoDisposable(view.scope())
                .subscribe { scheduled -> newState { copy(scheduled = scheduled) } }

        // Attach a contact
        view.attachContactIntent
                .doOnNext { newState { copy(attaching = false) } }
                .autoDisposable(view.scope())
                .subscribe { view.requestContact() }

        // Contact was selected for attachment
        view.contactSelectedIntent
                .subscribeOn(Schedulers.io())
                .autoDisposable(view.scope())
                .subscribe(
                    {
                        newState {
                            copy(attachments = attachments + Attachment(context, uri = it))
                        }
                    }
                ) { error ->
                    context.makeToast(R.string.compose_contact_error)
                    Timber.w(error)
                }

        // Detach an attachment
        view.attachmentDeletedIntent
                .filter { !send.locked }
                .autoDisposable(view.scope())
                .subscribe {
                    newState { copy(attachments = attachments - it) }

                    // if the attachment is backed by a local file, delete the file
                    it.removeCacheFile()
                }

        conversation
                .map { conversation -> conversation.draft }
                .distinctUntilChanged()
                .autoDisposable(view.scope())
                .subscribe { draft ->

                    // If text was shared into the conversation, it should take priority over the
                    // existing draft
                    //
                    // TODO: Show dialog warning user about overwriting draft
                    if (pendingSharedText.isNotBlank()) {
                        view.setDraft(pendingSharedText)
                        pendingSharedText = ""  // once: later drafts hold the user's edits
                    } else if (draft.isNotBlank() || composerText.isBlank()) {
                        // a resync forgets drafts: an empty one never erases what is typed
                        view.setDraft(draft)
                    }
                }

        // set canSend state depending on if there is text input or an attachment
        Observables.combineLatest(
            view.textChangedIntent,
            state
                .distinctUntilChanged { state -> state.attachments }
                .map { it.attachments.size }
        )
            .autoDisposable(view.scope())
            .subscribe {
                newState {
                    copy(
                        canSend = (it.first.isNotBlank() || (it.second > 0))
                    )
                }
            }

        // Show the remaining character counter when necessary
        view.textChangedIntent
                .observeOn(Schedulers.computation())
                .mapNotNull { draft -> tryOrNull { SmsMessage.calculateLength(draft, prefs.unicode.get()) } }
                .map { array ->
                    val messages = array[0]
                    val remaining = array[2]

                    when {
                        messages <= 1 && remaining > 10 -> ""
                        messages <= 1 && remaining <= 10 -> "$remaining"
                        else -> "$remaining / $messages"
                    }
                }
                .distinctUntilChanged()
                .autoDisposable(view.scope())
                .subscribe { remaining -> newState { copy(remaining = remaining) } }

        // Cancel the scheduled time
        view.scheduleCancelIntent
                .autoDisposable(view.scope())
                .subscribe { newState { copy(scheduled = 0) } }

        // Toggle to the next sim slot
        view.changeSimIntent
                .withLatestFrom(state) { _, state ->
                    val subs = subscriptionManager.activeSubscriptionInfoList
                    val subIndex = subs.indexOfFirst { it.subscriptionId == state.subscription?.subscriptionId }
                    val subscription = when {
                        subIndex == -1 -> null
                        subIndex < subs.size - 1 -> subs[subIndex + 1]
                        else -> subs[0]
                    }

                    if (subscription != null) {
                        context.getSystemService<Vibrator>()?.vibrate(40)
                        context.makeToast(context.getString(R.string.compose_sim_changed_toast,
                                subscription.simSlotIndex + 1, subscription.displayName))
                    }

                    newState { copy(subscription = subscription) }
                }
                .autoDisposable(view.scope())
                .subscribe()

        // speech recognition button clicked
        view.speechRecogniserIntent
            .autoDisposable(view.scope())
            .subscribe { view.startSpeechRecognition() }

        // shade clicked
        view.shadeIntent
            .autoDisposable(view.scope())
            .subscribe { newState { copy(attaching = false) } }

        // starting or stopping (change state) of audio message ui
        state
            .distinctUntilChanged { state -> state.audioMsgRecording }
            .skip(1)    // skip initial value
            .autoDisposable(view.scope())
            .subscribe {
                // stop any audio playback (ie from mms attachment or audio recorder)
                QkMediaPlayer.reset()

                // if leaving audio recording mode
                if (!it.audioMsgRecording) {
                    // ensure recording stopped and delete any recording file
                    FileUtils.deleteFile(MediaRecorderManager.stopRecording())
                    view.recordAudioStartStopRecording.onNext(false)
                }
            }

        // starting or stopping the recording of audio
        view.recordAudioStartStopRecording
            .autoDisposable(view.scope())
            .subscribe { start ->
                // if start recording
                if (start == true) {
                    view.recordAudioPlayerVisible.onNext(false)  // hide audio player

                    // check have permissions to record audio
                    if (permissionManager.hasRecordAudio().also {
                        if (!it) view.requestRecordAudioPermission()
                    }) {
                        // create bluetooth mic device manager
                        bluetoothMicManager?.close()
                        bluetoothMicManager = BluetoothMicManager(
                            context,
                            object : BluetoothMicManager.Callbacks {
                                override fun onNoDeviceFound() {
                                    // no bluetooth sco device found, use built-in mic
                                    this.onConnected(null)
                                }
                                override fun onDeviceFound(device: AudioDeviceInfo?) {
                                    // show bluetooth placeholder until bluetooth connected
                                    view.recordAudioMsgRecordVisible.onNext(false)
                                }
                                override fun onConnecting(device: AudioDeviceInfo?) { /* nothing */ }
                                override fun onConnected(device: AudioDeviceInfo?) {
                                    // show record button and chronometer, hide bluetooth placeholder
                                    view.recordAudioMsgRecordVisible.onNext(true)
                                    view.recordAudioChronometer.onNext(true)  // start chronometer
                                    MediaRecorderManager.startRecording(context, device)
                                }
                                override fun onDisconnected(device: AudioDeviceInfo?) {
                                    // if bluetooth disconnects, stop recording
                                    if (device != null) {
                                        view.recordAudioRecord.onNext(
                                            MicInputCloudView.ViewState.PAUSED_STATE
                                        )
                                    }
                                }
                            }
                        )
                        bluetoothMicManager?.startBluetoothDevice()
                    }
                } else {
                    // stop recording
                    bluetoothMicManager?.close()
                    view.recordAudioChronometer.onNext(false)  // stop chronometer
                    MediaRecorderManager.stopRecording()
                }
            }

        // record an audio message menu item or main mic icon
        view.recordAnAudioMessage
            .autoDisposable(view.scope())
            .subscribe {
                view.recordAudioStartStopRecording.onNext(true)  // start recording
                newState { copy( attaching = false, audioMsgRecording = true) }
            }

        // abort recording audio message button
        view.recordAudioAbort
            .observeOn(Schedulers.io())
            .autoDisposable(view.scope())
            .subscribe { newState { copy( audioMsgRecording = false) } }

        // main record/stop recording audio message button
        view.recordAudioRecord
            .autoDisposable(view.scope())
            .subscribe {
                if (it == MicInputCloudView.ViewState.PAUSED_STATE) {
                    view.recordAudioStartStopRecording.onNext(false)  // stop recording
                    view.recordAudioPlayerVisible.onNext(true)  // show audio player
                } else {  // state = start recording
                    FileUtils.deleteFile(MediaRecorderManager.uri)  // delete old recording file
                    view.recordAudioStartStopRecording.onNext(true)  // start new recording
                }
            }

        // attach recorded audio message button
        view.recordAudioAttach
            .autoDisposable(view.scope())
            .subscribe {
                MediaRecorderManager.stopRecording()

                try {
                    // create new filename for recorded file because leaving the recording ui
                    // will delete the original filename as a catch-all to not leave orphaned files
                    val (newUri, e) = FileUtils.create(
                        FileUtils.Location.Cache,
                        context,
                        "$AUDIO_FILE_PREFIX-${UUID.randomUUID()}$AUDIO_FILE_SUFFIX",
                        ""
                    )
                    if (e is Exception)
                        throw e

                    // rename recorded file to new name
                    FileUtils.renameTo(MediaRecorderManager.uri, newUri)

                    // attach newly named file to message
                    newState {
                        copy(
                            audioMsgRecording = false,
                            attachments = attachments + Attachment(context, newUri)
                        )
                    }
                }
                catch (e: Exception) { /* nothing */ }
            }

        // audio recording player play/pause button
        view.recordAudioPlayerPlayPause
            .autoDisposable(view.scope())
            .subscribe {
                when (it) {
                    QkMediaPlayer.PlayingState.Paused ->
                        view.recordAudioPlayerConfigUI.onNext(
                            QkMediaPlayer.PlayingState.Playing
                        )
                    QkMediaPlayer.PlayingState.Playing ->
                        view.recordAudioPlayerConfigUI.onNext(
                            QkMediaPlayer.PlayingState.Paused
                        )
                    else -> {
                        if (MediaRecorderManager.uri != Uri.EMPTY) {
                            QkMediaPlayer.setOnPreparedListener {
                                view.recordAudioPlayerConfigUI.onNext(
                                    QkMediaPlayer.PlayingState.Playing
                                )
                            }
                            QkMediaPlayer.setOnCompletionListener {
                                view.recordAudioPlayerConfigUI.onNext(
                                    QkMediaPlayer.PlayingState.Stopped
                                )
                            }

                            // start the media player play sequence
                            QkMediaPlayer.setAudioAttributes(
                                AudioAttributes.Builder()
                                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                                    .setUsage(AudioAttributes.USAGE_MEDIA)
                                    .build()
                            )

                            QkMediaPlayer.reset()

                            QkMediaPlayer.setDataSource(context, MediaRecorderManager.uri)

                            QkMediaPlayer.prepareAsync()
                        }
                    }
                }
            }

        // Send a message when the send button is clicked. The composer is only cleared once it is stored
        view.sendIntent
            .withLatestFrom(
                view.textChangedIntent,
                state,
                conversation,
                selectedChips
            ) { _, body, state, conversation, chips ->
                sendMessage(view, body.toString(), state, conversation, chips)
            }
            .autoDisposable(view.scope())
            .subscribe()

        view.cancelPreparingIntent
            .autoDisposable(view.scope())
            .subscribe { cancelPreparing() }

        composerEvents
            .autoDisposable(view.scope())
            .subscribe { event ->
                when (event) {
                    is ComposerEvent.Draft -> view.setDraft(event.text)
                    is ComposerEvent.Sent -> {
                        view.setDraft(event.draft)
                        view.focusMessage()
                        if (event.scheduled) context.makeToast(R.string.compose_scheduled_toast)
                    }
                    is ComposerEvent.Problem -> view.showMediaProblem(event.problem)
                }
            }

        // Navigate back
        view.optionsItemIntent
                .filter { it == android.R.id.home }
                .map { }
                .mergeWith(view.backPressedIntent)
                .withLatestFrom(state) { _, state ->
                    when {
                        state.selectedMessages > 0 -> view.clearSelection()
                        cancelPreparing() -> Unit
                        else -> {
                            closing = true
                            newState { copy(hasError = true) }
                        }
                    }
                }
                .autoDisposable(view.scope())
                .subscribe()

        // Delete the message
        view.confirmDeleteIntent
                .withLatestFrom(view.messagesSelectedIntent, conversation) { _, messages, conversation ->
                    deleteMessages.execute(DeleteMessages.Params(messages.toList(), conversation.id))
                }
                .autoDisposable(view.scope())
                .subscribe { view.clearSelection() }

        // clear the current message schedule, text and attachments
        view.clearCurrentMessageIntent
            .observeOn(AndroidSchedulers.mainThread())
            .filter { !send.locked }
            .withLatestFrom(state) { removeCacheFiles, state ->
                // remove attachments cache files if they exist and flagged to do so
                if (removeCacheFiles)
                    state.attachments.forEach { it.removeCacheFile() }

                view.setDraft("")
                newState {
                    copy(
                        editingMode = false,
                        attachments = listOf(),
                        scheduled = 0,
                    )
                }
            }
            .autoDisposable(view.scope())
            .subscribe()
    }

    private fun sendMessage(
        view: ComposeView,
        body: String,
        state: ComposeState,
        conversation: Conversation,
        chips: List<Recipient>
    ) {
        if (send.locked || keyboardCopies > 0) return

        if (!permissionManager.isDefaultSms()) {
            view.requestDefaultSms()
            return
        }

        if (!permissionManager.hasSendSms()) {
            view.requestSmsPermission()
            return
        }

        val configuredDelay = when (prefs.sendDelay.get()) {
            Preferences.SEND_DELAY_SHORT -> 3000
            Preferences.SEND_DELAY_MEDIUM -> 5000
            Preferences.SEND_DELAY_LONG -> 10000
            else -> 0
        }

        // exact alarms denied (ADR-029): a scheduled send prompts and is scheduled inexactly,
        // an undo-delay send goes out immediately; a message is never both sent and scheduled
        val alarmMode = AlarmPolicy.choose(Build.VERSION.SDK_INT, permissionManager.hasExactAlarms())
        var delay = configuredDelay
        if (state.scheduled != 0L) {
            if (SendTimingPolicy.scheduled(alarmMode) == SendTimingPolicy.Action.PROMPT_THEN_SCHEDULE_INEXACT)
                externalNavigator.showExactAlarmsSettings()
        } else if (configuredDelay != 0 &&
            SendTimingPolicy.undoDelay(alarmMode) == SendTimingPolicy.Action.SEND_NOW) {
            delay = 0
        }

        val scheduled = state.scheduled
        val subId = state.subscription?.subscriptionId ?: -1
        val conversationId = conversation.id
        val addresses = when (conversation.recipients.isNotEmpty()) {
            true -> conversation.recipients.map { it.address }
            false -> chips.map { chip -> chip.address }
        }
        val sendAsGroup = ((addresses.size > 1) && state.sendAsGroup)
        val originals = state.attachments.toList()

        val events = originals.takeIf { it.isNotEmpty() }?.let {
            mediaPreparer
                .prepare(MediaPrepareRequest(subId, addresses.size, body, originals))
                .subscribeOn(Schedulers.io())
                .observeOn(AndroidSchedulers.mainThread())
        }

        newState { copy(attaching = false) }
        send.start(
            events,
            originals.size,
            store = { items, onSuccess, onError ->
                val prepared = items.map { Attachment(context, it.uri) }
                if (scheduled != 0L) {
                    addScheduledMessage.executeWithResult(
                        AddScheduledMessage.Params(
                            scheduled, subId, addresses, sendAsGroup, body,
                            prepared.map { it.uri }, conversationId
                        ),
                        {
                            prepared.forEach { it.removeCacheFile() }  // it has its own copies
                            onSuccess()
                        },
                        onError
                    )
                } else {
                    sendNewMessage.executeWithResult(
                        SendNewMessage.Params(subId, 0, addresses, body, sendAsGroup, prepared, delay),
                        onSuccess,
                        onError
                    )
                }
            },
            onGifBecameStill = { context.makeToast(R.string.comfy_media_gif_still) },
            onSent = { onSent(conversationId, originals, scheduled != 0L) },
            onProblem = { problem -> onSendProblem(conversationId, body, problem) }
        )
    }

    private fun onSent(conversationId: Long, sent: List<Attachment>, scheduled: Boolean) {
        val (heldText, heldAttachments) = held.take()
        sent.forEach { it.removeCacheFile() }
        newState { copy(editingMode = false, attachments = attachments - sent + heldAttachments, scheduled = 0) }
        // a draft may have been saved while the media was being prepared
        saveDraft(conversationId, heldText)
        composerEvents.onNext(ComposerEvent.Sent(scheduled, heldText))
    }

    private fun onSendProblem(conversationId: Long, body: String, problem: MediaProblem) {
        val (heldText, heldAttachments) = held.take()
        newState { copy(attachments = attachments + heldAttachments) }
        val draft = HeldContent.join(body, heldText)
        if (!cleared && !closing) {
            // the dialog waits there if the screen is only in the background
            if (heldText.isNotBlank()) composerEvents.onNext(ComposerEvent.Draft(draft))
            composerEvents.onNext(ComposerEvent.Problem(problem))
        }
        if (onScreen()) return
        // nobody is looking: keep the text and say so
        if (draft.isNotBlank()) saveDraft(conversationId, draft)
        Schedulers.single().scheduleDirect { notificationManager.notifyReplyFailed(conversationId) }
    }

    private fun onScreen(): Boolean = !cleared && !closing && visible && composer?.isClosing() == false

    /** One thread, so a later draft never loses to an earlier one. */
    private fun saveDraft(conversationId: Long, draft: String) {
        Schedulers.single().scheduleDirect { conversationRepo.saveDraft(conversationId, draft) }
    }

    private fun cancelPreparing(): Boolean {
        if (!send.cancel()) return false
        val (text, attachments) = held.take()
        conversation.take(1).subscribe { restore(it.id, text, attachments) }
        return true
    }

    /** Adds to the composer, now or once the running send has ended. */
    private fun restore(conversationId: Long, text: String, added: List<Attachment>) {
        if (send.locked) {
            held.add(text, added)
            return
        }
        if (added.isNotEmpty()) newState { copy(attachments = attachments + added, attaching = false) }
        val draft = HeldContent.join(composerText, text)
        if (text.isNotBlank()) composerEvents.onNext(ComposerEvent.Draft(draft))
        if (!onScreen() && text.isNotBlank()) saveDraft(conversationId, draft)
    }

    private fun cancelDelayed(messageId: Long) {
        // stop the send first; nothing below may delay that
        messageRepo.cancelDelayedSmsAlarm(messageId)
        val message = messageRepo.getUnmanagedMessage(messageId) ?: return
        val conversationId = message.threadId
        val text = message.getText(false)

        // not disposed with the screen: with the alarm gone, the message has to end up in the composer
        Single.fromCallable { copyAttachments(message) }
            .subscribeOn(Schedulers.io())
            .onErrorReturnItem(emptyList())
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe { attachments ->
                actionDelayedMessage.execute(
                    ActionDelayedMessage.Params(messageId, ActionDelayedMessage.Action.Cancel)
                )
                restore(conversationId, text, attachments)
            }
    }

    /**
     * Local copies of a delayed message's attachments, because deleting the message removes its
     * mms:// parts. They may be of lower quality than the originals, having been fitted into the MMS.
     */
    private fun copyAttachments(message: Message): List<Attachment> =
        message.parts.filter { !(it.isSmil() || it.isText()) }
            .mapNotNull { part ->
                try {
                    // the name can come from another app's provider: keep it a plain file name
                    val filename = AttachmentFileName.sanitize(part.getBestFilename())

                    val (cacheFileUri, e) = FileUtils.createAndWrite(
                        context,
                        FileUtils.Location.Cache,
                        "$DELAY_CANCELLED_CACHED_ATTACHMENTS_FILE_PREFIX-${UUID.randomUUID()}/$filename",
                        part.type,
                        part.getUri().getResourceBytes(context)
                    )
                    if (e is Exception)
                        throw e

                    Attachment(context, cacheFileUri)
                } catch (e: Exception) {
                    null
                }
            }

    private fun attachKeyboardContent(content: InputContentInfoCompat) {
        setKeyboardCopies(keyboardCopies + 1)  // Send waits for the copy
        disposables += Single
            .fromCallable {
                val uri = content.contentUri
                val extension = MimeTypeMap.getSingleton()
                    .getExtensionFromMimeType(content.description.getMimeType(0))
                val file = KeyboardMedia.copy(context.cacheDir, uri.getName(context), extension) {
                    context.contentResolver.openInputStream(uri)
                }
                Attachment(context, Uri.fromFile(file))
            }
            .subscribeOn(Schedulers.io())
            .doFinally { tryOrNull { content.releasePermission() } }
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe(
                { attachment ->
                    restore(0, "", listOf(attachment))  // no text, so no draft to save
                    setKeyboardCopies(keyboardCopies - 1)
                },
                { error ->
                    setKeyboardCopies(keyboardCopies - 1)
                    Timber.w("keyboard content not attached: ${error.javaClass.simpleName}") // log-ok: exception class name only
                    composerEvents.onNext(ComposerEvent.Problem((error as? MediaException)?.problem ?: MediaProblem.Unreadable))
                }
            )
    }

    private fun setKeyboardCopies(count: Int) {
        keyboardCopies = count
        newState { copy(copyingKeyboard = count > 0) }
    }

    override fun onCleared() {
        cleared = true
        cancelPreparing()
        composer = null
        super.onCleared()
    }

}
