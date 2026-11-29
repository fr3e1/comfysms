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
package dev.octoshrimpy.quik.feature.conversations

import android.content.Context
import android.graphics.Typeface
import android.view.View
import android.view.ViewTreeObserver
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.text.buildSpannedString
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.SimpleItemAnimator
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.common.Navigator
import dev.octoshrimpy.quik.common.base.QkBindingViewHolder
import dev.octoshrimpy.quik.common.base.QkRealmAdapter
import dev.octoshrimpy.quik.common.motion.Motion
import dev.octoshrimpy.quik.common.motion.MotionPolicy
import dev.octoshrimpy.quik.common.motion.animateAppear
import dev.octoshrimpy.quik.common.util.Colors
import dev.octoshrimpy.quik.common.util.DateFormatter
import dev.octoshrimpy.quik.common.util.extensions.resolveThemeColor
import dev.octoshrimpy.quik.common.util.extensions.setTint
import dev.octoshrimpy.quik.databinding.ConversationListItemBinding
import dev.octoshrimpy.quik.model.Conversation
import dev.octoshrimpy.quik.util.PhoneNumberUtils
import dev.octoshrimpy.quik.util.Preferences
import io.reactivex.android.schedulers.AndroidSchedulers
import io.reactivex.disposables.CompositeDisposable
import io.reactivex.rxkotlin.plusAssign
import io.realm.OrderedRealmCollection
import io.reactivex.Observable
import javax.inject.Inject

class ConversationsAdapter @Inject constructor(
    private val colors: Colors,
    private val context: Context,
    private val dateFormatter: DateFormatter,
    private val navigator: Navigator,
    private val phoneNumberUtils: PhoneNumberUtils,
    private val prefs: Preferences,
    private val motionPolicy: MotionPolicy
) : QkRealmAdapter<Conversation, QkBindingViewHolder<ConversationListItemBinding>>() {
    private val disposables = CompositeDisposable()
    private val appearTracker = ListAppearTracker()
    private var recyclerView: RecyclerView? = null
    private var durationsCaptured = false
    private var defaultDurations = ItemDurations(0L, 0L, 0L, 0L)
    private var shownAvatars = true
    private var shownShape = Preferences.AVATAR_SHAPE_CIRCLE

    var hasScheduledConversation: Set<Long> = emptySet()
        set(value) {
            if (field == value) return
            val changed = ListDisplay.changedIds(field, value)
            field = value
            // Rebind only the rows whose scheduled badge flipped instead of invalidating everything
            val rows = data ?: return
            for (position in 0 until rows.size) {
                if (rows[position]?.id in changed) notifyItemChanged(position)
            }
        }

    init {
        // This is how we access the threadId for the swipe actions
        setHasStableIds(true)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QkBindingViewHolder<ConversationListItemBinding> {
        val layoutInflater = LayoutInflater.from(parent.context)
        val binding = ConversationListItemBinding.inflate(layoutInflater, parent, false)

        if (viewType == 1) {
            val textColorPrimary = parent.context.resolveThemeColor(android.R.attr.textColorPrimary)

            binding.title.setTypeface(binding.title.typeface, Typeface.BOLD)

            binding.snippet.setTypeface(binding.snippet.typeface, Typeface.BOLD)
            binding.snippet.setTextColor(textColorPrimary)
            binding.snippet.maxLines = 5

            binding.unread.isVisible = true

            binding.date.setTypeface(binding.date.typeface, Typeface.BOLD)
            binding.date.setTextColor(textColorPrimary)
        }

        return QkBindingViewHolder(binding).apply {
            binding.root.setOnClickListener {
                val conversation = getItem(adapterPosition) ?: return@setOnClickListener
                when (toggleSelection(conversation.id, false)) {
                    true -> binding.root.isActivated = isSelected(conversation.id)
                    false -> navigator.showConversation(conversation.id)
                }
            }
            binding.root.setOnLongClickListener {
                val conversation = getItem(adapterPosition) ?: return@setOnLongClickListener true
                toggleSelection(conversation.id)
                binding.root.isActivated = isSelected(conversation.id)
                true
            }
        }
    }

    override fun onBindViewHolder(holder: QkBindingViewHolder<ConversationListItemBinding>, position: Int) {
        val conversation = getItem(position) ?: return
        val binding = holder.binding

        // If the last message wasn't incoming, then the colour doesn't really matter anyway
        val lastMessage = conversation.lastMessage
        val recipient = when {
            conversation.recipients.size == 1 || lastMessage == null -> conversation.recipients.firstOrNull()
            else -> conversation.recipients.find { recipient ->
                phoneNumberUtils.compare(recipient.address, lastMessage.address)
            }
        }
        val theme = colors.theme(recipient).theme

        holder.itemView.isActivated = isSelected(conversation.id)

        val showAvatar = ListDisplay.showAvatar(prefs.avatarsInList.get())
        binding.avatars.isVisible = showAvatar
        if (showAvatar) {
            // Recipients first: a recycled view still holds the previous (possibly deleted) rows
            binding.avatars.recipients = conversation.recipients
            binding.avatars.setShape(prefs.avatarShape.get())
        }
        binding.title.collapseEnabled = conversation.recipients.size > 1
        binding.title.text = buildSpannedString {
            append(conversation.getTitle())
        }
        binding.date.text = conversation.date.takeIf { it > 0 }?.let(dateFormatter::getConversationTimestamp)
        binding.snippet.text = when {
            conversation.draft.isNotEmpty() -> context.getString(R.string.main_sender_draft, conversation.draft)
            conversation.me -> context.getString(R.string.main_sender_you, conversation.snippet)
            else -> conversation.snippet
        }

        // Make the preview in italics if draft
        if (conversation.draft.isNotEmpty()) binding.snippet.setTypeface(null, Typeface.ITALIC)

        binding.scheduled.isVisible = conversation.id in hasScheduledConversation

        binding.pinned.isVisible = conversation.pinned
        binding.unread.setTint(theme)

        // Rows appear once, on the first data load; every other bind (rebind, scroll, update) shows the final state
        if (appearTracker.shouldAnimate(conversation.id)) {
            binding.content.animateAppear(
                motionPolicy, Motion.LIST_TRANSLATE_DP, startDelay = motionPolicy.staggerDelay(position)
            )
        } else {
            binding.content.showFinalState()
        }
    }

    /**
     * Reduce motion (system scale 0 or the in-app toggle): every item animation gets duration 0. The animator itself
     * is never swapped (setItemAnimator mid-layout can corrupt the recycler's scrap state), only its durations.
     */
    private fun applyItemAnimator() {
        val animator = recyclerView?.itemAnimator ?: return
        val on = motionPolicy.enabled()
        animator.addDuration = if (on) defaultDurations.add else 0L
        animator.removeDuration = if (on) defaultDurations.remove else 0L
        animator.moveDuration = if (on) defaultDurations.move else 0L
        animator.changeDuration = if (on) defaultDurations.change else 0L
    }

    override fun updateData(data: OrderedRealmCollection<Conversation>?) {
        super.updateData(data)
        applyItemAnimator()

        if (appearTracker.onDataDelivered(data?.isLoaded == true, data?.size ?: 0)) {
            // Rows are bound during the next layout pass; close the window right before that frame is drawn
            val observer = recyclerView?.viewTreeObserver ?: return
            observer.addOnPreDrawListener(object : ViewTreeObserver.OnPreDrawListener {
                override fun onPreDraw(): Boolean {
                    recyclerView?.viewTreeObserver?.removeOnPreDrawListener(this)
                    appearTracker.onFirstDraw()
                    return true
                }
            })
        }
    }

    private fun View.showFinalState() {
        animate().cancel()
        alpha = 1f
        translationY = 0f
        scaleX = 1f
        scaleY = 1f
    }

    override fun onAttachedToRecyclerView(recyclerView: RecyclerView) {
        super.onAttachedToRecyclerView(recyclerView)
        this.recyclerView = recyclerView
        // The RecyclerView's own add/remove animations fight our first-load appear animation (they reset the same
        // view properties, leaving rows at alpha 0), so they are suppressed while that window is open.
        // Installed here, before the first layout; never swapped while laying out.
        if (recyclerView.itemAnimator !is ListItemAnimator) {
            recyclerView.itemAnimator = ListItemAnimator { appearTracker.isOpen || !motionPolicy.enabled() }
        }
        recyclerView.itemAnimator?.let {
            // Remember the library defaults once; a re-attach must not capture our zeroed values
            if (!durationsCaptured) {
                defaultDurations = ItemDurations(it.addDuration, it.removeDuration, it.moveDuration, it.changeDuration)
                durationsCaptured = true
            }
        }
        (recyclerView.itemAnimator as? SimpleItemAnimator)?.supportsChangeAnimations = false
        applyItemAnimator()

        // Avatar visibility/shape are bound per row, so rebind when either preference changes
        shownAvatars = prefs.avatarsInList.get()
        shownShape = prefs.avatarShape.get()
        disposables += Observable
            .merge(prefs.avatarsInList.asObservable().map { }, prefs.avatarShape.asObservable().map { })
            .observeOn(AndroidSchedulers.mainThread())
            .subscribe {
                if (shownAvatars != prefs.avatarsInList.get() || shownShape != prefs.avatarShape.get()) {
                    shownAvatars = prefs.avatarsInList.get()
                    shownShape = prefs.avatarShape.get()
                    notifyDataSetChanged()
                }
            }
    }

    override fun getItemId(position: Int): Long {
        return getItem(position)?.id ?: -1
    }

    override fun getItemViewType(position: Int): Int {
        return if (getItem(position)?.unread == false) 0 else 1
    }

    override fun onDetachedFromRecyclerView(recyclerView: RecyclerView) {
        super.onDetachedFromRecyclerView(recyclerView)
        this.recyclerView = null
        disposables.clear()
    }

}

private data class ItemDurations(val add: Long, val remove: Long, val move: Long, val change: Long)
