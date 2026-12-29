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

import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.Spannable
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.style.ClickableSpan
import android.text.style.StyleSpan
import android.text.style.URLSpan
import android.text.util.Linkify
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ProgressBar
import android.widget.TextView
import androidx.core.net.toUri
import com.jakewharton.rxbinding2.view.clicks
import com.moez.QKSMS.common.QkMediaPlayer
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.base.QkRealmAdapter
import dev.octoshrimpy.quik.common.base.QkViewHolder
import dev.octoshrimpy.quik.common.bubble.BubbleColors
import dev.octoshrimpy.quik.common.bubble.BubbleDrawableFactory
import dev.octoshrimpy.quik.common.bubble.BubbleShapeSpec
import dev.octoshrimpy.quik.common.motion.Motion
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import dev.octoshrimpy.quik.common.motion.animateAppear
import dev.octoshrimpy.quik.common.motion.morphIn
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.common.util.DateFormatter
import dev.octoshrimpy.quik.common.util.TextViewStyler
import dev.octoshrimpy.quik.common.util.extensions.dpToPx
import dev.octoshrimpy.quik.common.util.extensions.resolveThemeColor
import dev.octoshrimpy.quik.common.util.extensions.setPadding
import dev.octoshrimpy.quik.common.util.extensions.setTint
import dev.octoshrimpy.quik.common.util.extensions.setVisible
import dev.octoshrimpy.quik.common.util.extensions.withAlpha
import dev.octoshrimpy.quik.compat.SubscriptionManagerCompat
import dev.octoshrimpy.quik.extensions.isSmil
import dev.octoshrimpy.quik.extensions.isText
import dev.octoshrimpy.quik.extensions.joinTo
import dev.octoshrimpy.quik.extensions.truncateWithEllipses
import dev.octoshrimpy.quik.feature.compose.BubbleUtils.canGroup
import dev.octoshrimpy.quik.feature.compose.media.MediaText
import dev.octoshrimpy.quik.feature.chatbackground.BubblePair
import dev.octoshrimpy.quik.feature.chatbackground.ChatBackgroundRenderer
import dev.octoshrimpy.quik.feature.compose.part.PartsAdapter
import dev.octoshrimpy.quik.feature.extensions.isEmojiOnly
import dev.octoshrimpy.quik.feature.compose.reaction.ReactionBarTrigger
import dev.octoshrimpy.quik.feature.compose.reaction.ReactionRequest
import dev.octoshrimpy.quik.model.Conversation
import dev.octoshrimpy.quik.model.EmojiReaction
import dev.octoshrimpy.quik.model.Message
import dev.octoshrimpy.quik.model.Recipient
import dev.octoshrimpy.quik.databinding.MessageListItemInBinding
import dev.octoshrimpy.quik.databinding.MessageListItemOutBinding
import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.media.MmsSendError
import dev.octoshrimpy.quik.reaction.ReactionPolicy
import dev.octoshrimpy.quik.reaction.ReactionSender
import dev.octoshrimpy.quik.util.PhoneNumberUtils
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.disposables.Disposable
import io.reactivex.subjects.PublishSubject
import io.reactivex.subjects.Subject
import io.realm.RealmResults
import java.util.*
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Provider

class MessagesAdapter @Inject constructor(
    subscriptionManager: SubscriptionManagerCompat,
    private val context: Context,
    private val bubbleDrawableFactory: BubbleDrawableFactory,
    private val chatBackgroundRenderer: ChatBackgroundRenderer,
    private val colors: Colors,
    private val motionPolicy: MotionPolicy,
    private val dateFormatter: DateFormatter,
    private val partsAdapterProvider: Provider<PartsAdapter>,
    private val phoneNumberUtils: PhoneNumberUtils,
    private val prefs: Preferences,
    private val textViewStyler: TextViewStyler,
) : QkRealmAdapter<Message, QkViewHolder>() {
    class AudioState(
        var partId: Long = -1,
        var state: QkMediaPlayer.PlayingState = QkMediaPlayer.PlayingState.Stopped,
        var seekBarUpdater: Disposable? = null,
        var viewHolder: QkViewHolder? = null
    )

    companion object {
        private const val VIEW_TYPE_MESSAGE_IN = 0
        private const val VIEW_TYPE_MESSAGE_OUT = 1
        // incoming layout; its own type so its body listeners never reach a recycled ordinary bubble
        private const val VIEW_TYPE_MESSAGE_DOWNLOAD = 2

        private const val MAX_MESSAGE_DISPLAY_LENGTH = 5000
    }

    // click events passed back to compose view model
    val partClicks: Subject<Long> = PublishSubject.create()
    val messageLinkClicks: Subject<Uri> = PublishSubject.create()
    val cancelSendingClicks: Subject<Long> = PublishSubject.create()
    val sendNowClicks: Subject<Long> = PublishSubject.create()
    val resendClicks: Subject<Long> = PublishSubject.create()
    val downloadRetryClicks: Subject<Long> = PublishSubject.create()
    val partContextMenuRegistrar: Subject<View> = PublishSubject.create()
    val reactionClicks: Subject<Long> = PublishSubject.create()
    val reactionRequests: Subject<ReactionRequest> = PublishSubject.create()

    // size of the selection, kept from this adapter's own (synchronous) selectionChanges
    private var selectedCount = 0

    // chip text last shown per message id, so a later change can animate and the first bind does not
    private val shownChipText = HashMap<Long, String>()

    init {
        selectionChanges.subscribe { selectedCount = it.size }
    }

    var data: Pair<Conversation, RealmResults<Message>>? = null
        set(value) {
            if (field === value) return

            field = value
            contactCache.clear()

            // the first delivered data set is never animated; later messages that land at the end are
            val threadId = value?.first?.takeIf { it.isValid }?.id
            if (threadId != animationThreadId) {
                animationThreadId = threadId
                firstDataIds = null
                animatedIds.clear()
            }
            if (firstDataIds == null && value != null && value.second.isValid)
                firstDataIds = value.second.mapTo(HashSet()) { it.id }

            updateData(value?.second)
        }

    /**
     * Safely return the conversation, if available
     */
    private val conversation: Conversation?
        get() = data?.first?.takeIf { it.isValid }

    private val contactCache = ContactCache()
    private val expanded = HashMap<Long, Boolean>()
    private val subs = subscriptionManager.activeSubscriptionInfoList

    var theme: Colors.Theme = colors.theme()

    // background state of the open conversation, cached so binding does not read prefs per message
    private var chatThreadId = 0L
    private var backgroundIsImage = false
    private var matchedBubbles: BubblePair? = null

    // layout defaults, captured before the first override so a recycled view can go back to them
    private var defaultOutTextColors: ColorStateList? = null
    private var defaultOutLinkColors: ColorStateList? = null
    private var defaultInLinkColors: ColorStateList? = null

    /** Sets the conversation whose background and matched bubble colours the list follows (0 = global). */
    fun setChatThreadId(threadId: Long) {
        chatThreadId = maxOf(threadId, 0L)
        refreshChatBackground()
    }

    /** Re-reads the effective background and matched bubble colours; rebinds the list if either changed. */
    fun refreshChatBackground() {
        val isImage = chatBackgroundRenderer.effective(chatThreadId).mode == Preferences.CHAT_BG_IMAGE
        val matched = chatBackgroundRenderer.matchedBubbles(chatThreadId, context)
        if (isImage == backgroundIsImage && matched == matchedBubbles) return
        backgroundIsImage = isImage
        matchedBubbles = matched
        notifyDataSetChanged()
    }

    private val audioState = AudioState()

    // ids of the first delivered data set, and of messages already animated in (never re-animated on rebind)
    private var firstDataIds: Set<Long>? = null
    private val animatedIds = HashSet<Long>()
    private var animationThreadId: Long? = null
    private val appearingViews = java.util.WeakHashMap<View, Long>()

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QkViewHolder {
        // Use the parent's context to inflate the layout, otherwise link clicks will crash the app
        val inflater = LayoutInflater.from(parent.context)

        val view: View
        val body: TextView
        val parts: View
        val status: View
        val timestamp: View

        if (viewType == VIEW_TYPE_MESSAGE_OUT) {
            val binding = MessageListItemOutBinding.inflate(inflater, parent, false)
            view = binding.root
            body = binding.body
            parts = binding.parts
            status = binding.status
            timestamp = binding.timestamp
            binding.cancelIcon.setTint(theme.theme)
            binding.cancel.setTint(theme.theme)
            binding.sendNowIcon.setTint(theme.theme)
            binding.resendIcon.setTint(theme.theme)
        } else {
            val binding = MessageListItemInBinding.inflate(inflater, parent, false)
            view = binding.root
            body = binding.body
            parts = binding.parts
            status = binding.status
            timestamp = binding.timestamp
        }

        body.hyphenationFrequency = Layout.HYPHENATION_FREQUENCY_NONE

        // register recycler view with compose activity for context menus
        partContextMenuRegistrar.onNext(parts)

        return QkViewHolder(view).apply {
            view.setOnClickListener {
                if (!toggleIfSelecting(this)) getItem(adapterPosition)?.let {
                    expanded[it.id] = MessageDecorations.nextExpanded(
                        prefs.timestampMode.get(),
                        timestampVisible = timestamp.visibility == View.VISIBLE,
                        statusVisible = status.visibility == View.VISIBLE
                    )
                    notifyItemChanged(adapterPosition)
                }
            }

            // links are opened by our movement method only, so a hold or a selecting tap cannot open one
            body.linksClickable = false
            body.movementMethod = MessageLinkMovementMethod { selectedCount > 0 }
            body.setOnClickListener { toggleIfSelecting(this) }

            // children that take touches would otherwise swallow the row's long press
            listOf(view, body, view.findViewById(R.id.reactionText)).forEach {
                it.setOnLongClickListener { onMessageLongClick(this) }
            }
        }
    }

    /** While messages are selected a tap anywhere on a message toggles it. */
    private fun toggleIfSelecting(holder: QkViewHolder): Boolean {
        val id = getItem(holder.adapterPosition)?.id ?: return false
        if (!toggleSelection(id, false)) return false
        holder.itemView.isActivated = isSelected(id)
        return true
    }

    /** Returns false, leaving the press to the attachment's context menu, only if asked and already selected. */
    private fun onMessageLongClick(holder: QkViewHolder, menuIfSelected: Boolean = false): Boolean {
        val message = getItem(holder.adapterPosition) ?: return true
        if (menuIfSelected && isSelected(message.id)) return false

        val before = selectedCount
        toggleSelection(message.id)
        holder.itemView.isActivated = isSelected(message.id)

        val eligible = ReactionPolicy.canReact(
            true, ReactionPolicy.candidateOf(message), System.currentTimeMillis()
        )
        if (ReactionBarTrigger.shouldShow(
                before, selectedCount, isSelected(message.id), prefs.reactionsEnabled.get(), eligible
            )) {
            val ownEmoji = message.emojiReactions
                .firstOrNull { reaction -> reaction.senderAddress == EmojiReaction.SELF_ADDRESS }
                ?.emoji
            val body = holder.itemView.findViewById<View>(R.id.body)
            val anchor = if (body.visibility == View.VISIBLE) body else holder.itemView.findViewById(R.id.parts)
            reactionRequests.onNext(ReactionRequest(message.id, anchor, ownEmoji))
        }
        return true
    }

    override fun onBindViewHolder(holder: QkViewHolder, position: Int) {
        val message = getItem(position) ?: return
        val previous = if (position == 0) null else getItem(position - 1)
        val next = if (position == itemCount - 1) null else getItem(position + 1)

        val theme = when (message.isOutgoingMessage()) {
            true -> colors.theme()
            false -> colors.theme(contactCache[message.address])
        }

        // Update the selected state
        holder.itemView.isActivated = isSelected(message.id) || highlight == message.id

        // Get views based on message type
        val isOutgoing = message.isMe()

        // Bubble fill: incoming follows the conversation override / pref / theme, outgoing the pref / default
        // (matched colours from the chat background, when enabled, override both)
        val matched = matchedBubbles
        val bubbleFill = if (isOutgoing)
            BubbleFills.outgoing(
                matched,
                prefs.bubbleOutColor.get(),
                holder.itemView.context.resolveThemeColor(R.attr.bubbleColor)
            )
        else
            BubbleFills.incoming(
                matched,
                prefs.bubbleInColor.get(),
                contactCache[message.address]?.let { recipient ->
                    prefs.theme(recipient.id).takeIf { it.isSet }?.get()
                },
                theme.theme
            )

        val timestamp: TextView
        val simIndex: TextView
        val sim: ImageView
        val body: TextView
        val parts: androidx.recyclerview.widget.RecyclerView
        val reactions: View
        val reactionText: TextView
        val status: TextView

        if (isOutgoing) {
            val binding = MessageListItemOutBinding.bind(holder.itemView)
            timestamp = binding.timestamp
            simIndex = binding.simIndex
            sim = binding.sim
            body = binding.body
            parts = binding.parts
            reactions = binding.reactions
            reactionText = binding.reactionText
            status = binding.status

            // bind the cancelFrame (cancel button) and send now button
            val isCancellable = message.isSending() && message.date > System.currentTimeMillis()

            if (isCancellable) {
                binding.cancelFrame.visibility = View.VISIBLE
                binding.sendNowIcon.visibility = View.VISIBLE

                binding.cancelFrame.setOnClickListener { cancelSendingClicks.onNext(message.id) }
                binding.sendNowIcon.setOnClickListener { sendNowClicks.onNext(message.id) }

                binding.cancel.progress = 2

                val delay = when (prefs.sendDelay.get()) {
                    Preferences.SEND_DELAY_SHORT -> 3000
                    Preferences.SEND_DELAY_MEDIUM -> 5000
                    Preferences.SEND_DELAY_LONG -> 10000
                    else -> 0
                }
                val progress =
                    (1 - (message.date - System.currentTimeMillis()) / delay.toFloat()) * 100

                ObjectAnimator.ofInt(binding.cancel, "progress", progress.toInt(), 100)
                    .setDuration(message.date - System.currentTimeMillis())
                    .start()
            } else {
                binding.cancelFrame.visibility = View.GONE
                binding.sendNowIcon.visibility = View.GONE

                binding.cancelFrame.setOnClickListener(null)
                binding.sendNowIcon.setOnClickListener(null)
            }

            // bind the resend icon view
            if (message.isFailedMessage()) {
                binding.resendIcon.visibility = View.VISIBLE
                binding.resendIcon.clicks().subscribe {
                    resendClicks.onNext(message.id)
                    binding.resendIcon.visibility = View.GONE
                }
            } else {
                binding.resendIcon.visibility = View.GONE
            }

            body.apply {
                if (defaultOutTextColors == null) {
                    defaultOutTextColors = textColors
                    defaultOutLinkColors = linkTextColors
                }
                if (BubbleFills.forcesTextColor(matched, prefs.bubbleOutColor.get())) {
                    setTextColor(BubbleColors.textColor(bubbleFill))
                    if (matched != null) setLinkTextColor(BubbleColors.textColor(bubbleFill))
                    else setLinkTextColor(defaultOutLinkColors)
                } else {
                    setTextColor(defaultOutTextColors)
                    setLinkTextColor(defaultOutLinkColors)
                }
                highlightColor = theme.theme.withAlpha(0x5d)
            }
        } else {
            val binding = MessageListItemInBinding.bind(holder.itemView)
            timestamp = binding.timestamp
            simIndex = binding.simIndex
            sim = binding.sim
            body = binding.body
            parts = binding.parts
            reactions = binding.reactions
            reactionText = binding.reactionText
            status = binding.status

            // Bind the avatar and bubble colour
            val avatarSlot = MessageDecorations.avatarSlot(
                prefs.avatarsInChat.get(), isOutgoing = false, canGroupWithNext = canGroup(message, next)
            )
            binding.avatar.apply {
                setRecipient(contactCache[message.address])
                setShape(prefs.avatarShape.get())
                visibility = when (avatarSlot) {
                    MessageDecorations.AvatarSlot.VISIBLE -> View.VISIBLE
                    MessageDecorations.AvatarSlot.INVISIBLE -> View.INVISIBLE
                    MessageDecorations.AvatarSlot.GONE -> View.GONE
                }
            }

            body.apply {
                if (defaultInLinkColors == null) {
                    defaultInLinkColors = linkTextColors
                }
                setTextColor(BubbleColors.textColor(bubbleFill))
                if (matched != null) setLinkTextColor(BubbleColors.textColor(bubbleFill))
                else setLinkTextColor(defaultInLinkColors)
                highlightColor = R.attr.bubbleColor.withAlpha(0x5d)
            }
        }

        val subject = message.getCleansedSubject()

        var isMsgTextTruncated = false

        // get message text to display, which may need to be truncated
        val displayText = subject.joinTo(message.getText(false), "\n").let {
            isMsgTextTruncated = (it.length > MAX_MESSAGE_DISPLAY_LENGTH)

            // make subject sub-string bold, if subject is not blank
            if (subject.isNotBlank())
                SpannableString(it.truncateWithEllipses(MAX_MESSAGE_DISPLAY_LENGTH)).apply {
                    setSpan(
                        StyleSpan(Typeface.BOLD),
                        0,
                        subject.length,
                        Spannable.SPAN_INCLUSIVE_EXCLUSIVE
                    )
                }
            else
                it.truncateWithEllipses(MAX_MESSAGE_DISPLAY_LENGTH)
        }

        // Bind the message status
        bindStatus(status, isMsgTextTruncated, message, next)

        // Bind the timestamp
        val subscription = subs.find { it.subscriptionId == message.subId }

        timestamp.apply {
            if (backgroundIsImage)
                setShadowLayer(4f * resources.displayMetrics.density, 0f, 0f, 0xCC000000.toInt())
            else
                setShadowLayer(0f, 0f, 0f, 0)
            text = dateFormatter.getMessageTimestamp(message.date)
            setVisible(
                MessageDecorations.showTimestamp(
                    mode = prefs.timestampMode.get(),
                    dateMillis = message.date,
                    previousDateMillis = previous?.date,
                    subIdChanged = message.subId != previous?.subId,
                    subscriptionKnown = subscription != null,
                    revealed = expanded[message.id] == true
                )
            )
        }

        simIndex.text = subscription?.simSlotIndex?.plus(1)?.toString()

        ((message.subId != previous?.subId) && (subscription != null) && (subs.size > 1)).also {
            sim.setVisible(it)
            simIndex.setVisible(it)
        }

        // Bind the grouping
        holder.itemView.setPadding(
            bottom = if (canGroup(message, next)) 0 else 16.dpToPx(context)
        )

        // Bind the body text
        val emojiOnly = displayText.isEmojiOnly()
        textViewStyler.setTextSize(
            body,
            when (emojiOnly) {
                true -> TextViewStyler.SIZE_EMOJI
                false -> TextViewStyler.SIZE_PRIMARY
            }
        )

        val spanString = SpannableStringBuilder(displayText)

        when (prefs.messageLinkHandling.get()) {
            Preferences.MESSAGE_LINK_HANDLING_BLOCK -> body.autoLinkMask = 0
            Preferences.MESSAGE_LINK_HANDLING_ASK -> {
                //  manually handle link clicks if user has set to ask before opening links
                Linkify.addLinks(spanString, body.autoLinkMask)

                spanString.apply {
                    for (span in getSpans(0, length, URLSpan::class.java)) {
                        // set handler for when user touches a link into new span
                        setSpan(
                            object : ClickableSpan() {
                                override fun onClick(widget: View) {
                                    messageLinkClicks.onNext(span.url.toUri())
                                }
                            },
                            getSpanStart(span),
                            getSpanEnd(span),
                            getSpanFlags(span)
                        )

                        // remove original span
                        removeSpan(span)
                    }
                }
            }
        }

        body.apply {
            text = spanString
            setVisible(message.isSms() || spanString.isNotBlank())

            // the bubble drawable carries its own fill, so drop any tint left from the layout
            backgroundTintList = null
            if (emojiOnly) {
                setBackgroundResource(R.drawable.message_emoji)
                setPaddingRelative(0, 8.dpToPx(context), 0, 8.dpToPx(context))
            } else {
                val position = BubbleShapeSpec.position(
                    canGroupWithPrevious = canGroup(message, previous) ||
                            message.parts.any { !it.isSmil() && !it.isText() },
                    canGroupWithNext = canGroup(message, next)
                )
                background = bubbleDrawableFactory.create(
                    prefs.bubbleStyle.get(),
                    position,
                    isOutgoing,
                    bubbleFill,
                    layoutDirection == View.LAYOUT_DIRECTION_RTL
                )
                setPaddingRelative(
                    12.dpToPx(context), 8.dpToPx(context), 12.dpToPx(context), 8.dpToPx(context)
                )
            }
        }

        // Bind the parts
        parts.adapter = partsAdapterProvider.get().apply {
            this.theme = theme
            setData(message, previous, next, holder, audioState)
            contextMenuValue = message.id
            onLongClick = { menuIfSelected -> onMessageLongClick(holder, menuIfSelected) }
            onFileClick = { toggleIfSelecting(holder) }
            // part clicks gets passed back to compose view model
            clicks.filter { !toggleIfSelecting(holder) }.subscribe(partClicks)
        }

        showEmojiReactions(reactions, reactionText, message)

        bindDownloadState(holder.itemView, body, parts, message)

        bindAppearAnimation(holder.itemView, message, position)
    }

    /** A received MMS without content: the bubble says where the download stands; failed ones retry on tap. */
    private fun bindDownloadState(item: View, body: TextView, parts: View, message: Message) {
        val state = message.mediaDownloadState()
        val text = MediaText.download(state) ?: return

        parts.visibility = View.GONE
        body.setTextIsSelectable(false)
        body.movementMethod = null
        body.setText(text)
        body.visibility = View.VISIBLE
        body.setOnClickListener {
            if (state == MmsDownloadPolicy.State.FAILED && selectedCount == 0) downloadRetryClicks.onNext(message.id)
            else item.performClick()
        }
        body.setOnLongClickListener { item.performLongClick() }
    }

    /**
     * Animates a message that arrived after the first data set and sits at the end of the list, once.
     * Every other bind (including recycled views) is put back to its resting state.
     */
    private fun bindAppearAnimation(view: View, message: Message, position: Int) {
        val isNew = firstDataIds?.contains(message.id) == false &&
                position == itemCount - 1 &&
                animatedIds.add(message.id)

        when {
            isNew -> {
                appearingViews[view] = message.id
                if (message.isMe())
                    view.animateAppear(motionPolicy, Motion.SEND_TRANSLATE_DP, Motion.SEND_START_SCALE)
                else
                    view.animateAppear(motionPolicy, Motion.RECEIVE_TRANSLATE_DP)
            }
            // a rebind of the message whose appear animation is running must not cancel it
            appearingViews[view] == message.id -> Unit
            view.alpha != 1f || view.translationY != 0f || view.scaleX != 1f || view.scaleY != 1f -> {
                appearingViews.remove(view)
                view.animate().cancel()
                view.alpha = 1f
                view.translationY = 0f
                view.scaleX = 1f
                view.scaleY = 1f
            }
        }
    }

    private fun showEmojiReactions(reactionsContainer: View, reactionTextView: TextView, message: Message) {
        val reactions = message.emojiReactions.filter { ReactionSender.isDisplayed(it.senderAddress) }
        val hasReactions = reactions.isNotEmpty()

        if (hasReactions) {
            val uniqueEmojis = reactions.map { it.emoji }.distinct()
            val totalCount = reactions.size

            // Show unique emojis followed by total count
            val reactionText = if (totalCount == 1) {
                uniqueEmojis.first()
            } else {
                "${uniqueEmojis.joinToString("")}\u00A0$totalCount"
            }

            val previousText = shownChipText.put(message.id, reactionText)
            reactionTextView.text = reactionText
            reactionTextView.setOnClickListener { reactionClicks.onNext(message.id) }
            reactionsContainer.setVisible(true)
            if (previousText != null && previousText != reactionText) reactionsContainer.morphIn(motionPolicy)
        } else {
            shownChipText.remove(message.id)
            reactionsContainer.setVisible(false)
            reactionTextView.setOnClickListener(null)
        }
    }


    private fun bindStatus(
        statusView: TextView,
        bodyTextTruncated: Boolean,
        message: Message,
        next: Message?
    ) {
        statusView.apply {
            val simLabel = subs.find { it.subscriptionId == message.subId }
                ?.simSlotIndex
                ?.plus(1)
                ?.takeIf { subs.size > 1 }
                ?.let { context.getString(R.string.message_status_sim, it) }
            val statusText = when {
                message.isSending() -> context.getString(R.string.message_status_sending)
                message.isDelivered() -> context.getString(
                    R.string.message_status_delivered,
                    dateFormatter.getTimestamp(message.dateSent)
                )
                message.isFailedMessage() -> failedStatus(message)
                bodyTextTruncated -> context.getString(R.string.message_body_too_long_to_display)
                (!message.isMe() && (conversation?.recipients?.size ?: 0) > 1) ->
                    // incoming group message
                    "${contactCache[message.address]?.getDisplayName()} • ${
                        dateFormatter.getTimestamp(message.date)}"
                else -> dateFormatter.getTimestamp(message.date)
            }
            text = simLabel?.let { "$statusText • $it" } ?: statusText

            val age = TimeUnit.MILLISECONDS.toMinutes(
                System.currentTimeMillis() - message.date
            )

            setVisible(
                when {
                    expanded[message.id] == true -> true
                    message.isSending() -> true
                    message.isFailedMessage() -> true
                    bodyTextTruncated -> true
                    expanded[message.id] == false -> false
                    ((conversation?.recipients?.size ?: 0) > 1) &&
                            !message.isMe() && next?.compareSender(message) != true -> true
                    (message.isDelivered() &&
                            (next?.isDelivered() != true) &&
                            (age <= BubbleUtils.TIMESTAMP_THRESHOLD)) -> true

                    else -> false
                }
            )
        }
    }

    private fun failedStatus(message: Message): String {
        val reason = if (message.isMms())
            MediaText.sendError(MmsSendError.kindOf(true, message.errorCode)) else null
        return if (reason == null) context.getString(R.string.message_status_failed)
        else context.getString(R.string.comfy_send_error_retry_suffix, context.getString(reason))
    }

    override fun getItemId(position: Int): Long {
        return getItem(position)?.id ?: -1
    }

    override fun getItemViewType(position: Int): Int {
        val message = getItem(position) ?: return -1
        if (message.mediaDownloadState() != MmsDownloadPolicy.State.NONE) return VIEW_TYPE_MESSAGE_DOWNLOAD
        return when (message.isMe()) {
            true -> VIEW_TYPE_MESSAGE_OUT
            false -> VIEW_TYPE_MESSAGE_IN
        }
    }

    fun expandMessages(messageIds: List<Long>, expand: Boolean) {
        messageIds.forEach { expanded[it] = expand }
        notifyDataSetChanged()
    }

    /**
     * Cache the contacts in a map by the address, because the messages we're binding don't have
     * a reference to the contact.
     */
    private inner class ContactCache : HashMap<String, Recipient?>() {
        override fun get(key: String): Recipient? {
            if (super.get(key)?.isValid != true)
                set(
                    key,
                    conversation?.recipients?.firstOrNull {
                        phoneNumberUtils.compare(it.address, key)
                    }
                )

            return super.get(key)?.takeIf { it.isValid }
        }

    }
}
