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
package dev.octoshrimpy.quik.repository

import android.content.Context
import com.squareup.moshi.Moshi
import dev.octoshrimpy.quik.model.EmojiReaction
import dev.octoshrimpy.quik.model.Message
import dev.octoshrimpy.quik.reaction.OwnReaction
import dev.octoshrimpy.quik.reaction.ReactionLifecycle
import dev.octoshrimpy.quik.reaction.ReactionSender
import dev.octoshrimpy.quik.reaction.ReactionText
import dev.octoshrimpy.quik.util.EmojiPatternStrings
import io.realm.Realm
import io.realm.Sort
import timber.log.Timber
import javax.inject.Inject

class EmojiReactionRepositoryImpl @Inject constructor(
    private val context: Context,
    private val moshi: Moshi,
) : EmojiReactionRepository {
    companion object {
        /**
         * How many recent messages a text-matched reaction scans before giving up.
         * It is highly unlikely that someone would react to a text over 500 messages away
         * so we can set this limit.
        */
        private const val MAX_TEXT_MATCH_CANDIDATES = 500L

        /** Give a bit of slack for messages potentially being in the wrong order */
        private const val MESSAGE_DATE_TOLERANCE_MS = 60_000L
        private const val MESSAGE_TRUNCATION_DELIMITER = "\u2026"
    }

    // We use an ordered map to make sure we can test tapback regexes before generic ones
    private val reactionPatterns: LinkedHashMap<Regex, (MatchResult) -> ParsedEmojiReaction?> = linkedMapOf(
        Regex(ReactionText.GOOGLE_ADDED_REGEX) to { match ->
            ParsedEmojiReaction(
            match.groupValues[1], match.groupValues[2]
            )
        }
    )
    private val removalPatterns: LinkedHashMap<Regex, (MatchResult) -> ParsedEmojiReaction?> = linkedMapOf(
        Regex(ReactionText.GOOGLE_REMOVED_REGEX) to { match ->
            ParsedEmojiReaction(
                match.groupValues[1], match.groupValues[2], isRemoval = true
            )
        }
    )

    init {
        val assetEntries = loadEmojiPatternEntriesFromAssets()
        assetEntries.forEach { (localeTag, strings) ->
            try {
                addPatternsForLocaleStrings(localeTag, strings, reactionPatterns, removalPatterns)
            } catch (e: Exception) {
                Timber.w(e, "Failed to load asset patterns for locale: $localeTag")
            }
        }
        Timber.i("Loaded emoji reaction patterns for locales: ${assetEntries.map { it.first }}")
    }

    private fun addPatternsForLocaleStrings(
        localeTag: String,
        strings: EmojiPatternStrings,
        reactionPatterns: LinkedHashMap<Regex, (MatchResult) -> ParsedEmojiReaction?>,
        removalPatterns: LinkedHashMap<Regex, (MatchResult) -> ParsedEmojiReaction?>
    ) {
        // iOS tapbacks (important to add these before generic emoji patterns as the regexes may overlap)
        listOf(
            Triple("❤\ufe0f", strings.iosHeartAdded, strings.iosHeartRemoved),
            Triple("👍", strings.iosLikeAdded, strings.iosLikeRemoved),
            Triple("👎", strings.iosDislikeAdded, strings.iosDislikeRemoved),
            Triple("😂", strings.iosLaughAdded, strings.iosLaughRemoved),
            Triple("‼\ufe0f", strings.iosExclamationAdded, strings.iosExclamationRemoved),
            Triple("❓", strings.iosQuestionMarkAdded, strings.iosQuestionMarkRemoved)
        ).forEach { (emoji, added, removed) ->
            added?.takeIf { it.isNotBlank() }
                ?.let {
                reactionPatterns[Regex(it)] =
                    { match -> ParsedEmojiReaction(emoji, match.groupValues[1]) }
            }
            removed?.takeIf { it.isNotBlank() }
                ?.let {
                removalPatterns[Regex(it)] =
                    { match -> ParsedEmojiReaction(emoji, match.groupValues[1], isRemoval = true) }
            }
        }

        // Generic iOS emoji patterns
        strings.iosGenericAdded?.takeIf { it.isNotBlank() }
            ?.let { pattern ->
            reactionPatterns[Regex(pattern)] = { match ->
                // TODO: localize "with a sticker"
                if (match.groupValues.getOrNull(1) == "with a sticker") null
                else ParsedEmojiReaction(match.groupValues[1], match.groupValues[2])
            }
        }
        strings.iosGenericRemoved?.takeIf { it.isNotBlank() }
            ?.let { pattern ->
            removalPatterns[Regex(pattern)] = { match ->
                ParsedEmojiReaction(match.groupValues[1], match.groupValues[2], isRemoval = true)
            }
        }

        Timber.d("Loaded emoji regex patterns for $localeTag from assets")
    }

    private fun loadEmojiPatternEntriesFromAssets(): List<Pair<String, EmojiPatternStrings>> {
        val dir = "emojis"
        val files = context.assets.list(dir) ?: emptyArray()
        return files.filter { it.endsWith(".json", ignoreCase = true) }
            .mapNotNull { filename ->
                val localeTag = filename.removeSuffix(".json")
                try {
                    val json = context.assets.open("$dir/$filename")
                        .bufferedReader().use {
                            it.readText()
                        }
                    val data = parseEmojiPatternsJson(json)
                    localeTag to data
                } catch (e: Exception) {
                    Timber.w(e, "Failed parsing emoji patterns asset: $filename") // log-ok: bundled asset name
                    null
                }
            }
    }

    private fun parseEmojiPatternsJson(json: String): EmojiPatternStrings {
        val adapter = moshi.adapter(EmojiPatternStrings::class.java)
        return requireNotNull(adapter.fromJson(json)) { "Invalid emoji patterns JSON" }
    }

    override fun parseEmojiReaction(body: String): ParsedEmojiReaction? {
        val removal = parseRemoval(body)
        if (removal != null) return removal

        for ((pattern, parser) in reactionPatterns) {
            val match = pattern.find(body) ?: continue
            val result = parser(match) ?: continue

            Timber.d("Reaction pattern matched")
            return result
        }

        return null
    }

    private fun parseRemoval(body: String): ParsedEmojiReaction? {
        for ((pattern, parser) in removalPatterns) {
            val match = pattern.find(body) ?: continue
            val result = parser(match) ?: continue

            Timber.d("Removal pattern matched")
            return result
        }

        return null
    }

    private fun parseTruncatedMessages(originalMessageText: String): Regex {
        val reactionText = originalMessageText.trim()

        val delimiter = MESSAGE_TRUNCATION_DELIMITER
        val index = reactionText.lastIndexOf(delimiter)
        val regexPattern = if (index == -1) {
            Regex.escape(reactionText)
        } else {
            val before = reactionText.take(index)
            Regex.escape(before) + ".*"
        }
        return Regex("^$regexPattern$", RegexOption.DOT_MATCHES_ALL)
    }

    /**
     * Search for messages in the same thread with matching text content
     * We'll search recent messages first
     */
    override fun findTargetMessage(
        threadId: Long,
        originalMessageText: String,
        realm: Realm,
        reactionDate: Long?,
    ): Message? {
        // Bound the search by assuming that target messages can't be newer than their reaction
        // But since order can occasionally be messed up (in MMS usually) add a tolerance of 60 seconds
        val latestDate = reactionDate?.plus(MESSAGE_DATE_TOLERANCE_MS)

        fun candidateQuery() = realm.where(Message::class.java)
            .equalTo("threadId", threadId)
            .apply { latestDate?.let { lessThanOrEqualTo("date", it) } }

        // Match the text directly with the messages that do not have the delimiter
        if (!originalMessageText.contains(MESSAGE_TRUNCATION_DELIMITER)) {
            candidateQuery()
                .equalTo("body", originalMessageText)
                .sort("date", Sort.DESCENDING)
                .findFirst()
                ?.let {
                    Timber.d("Found reaction target by exact body: message ID ${it.id}")
                    return it
                }
        }

        // If the message isn't matched directly, fetch all the messages that could be the target
        val candidates = candidateQuery()
            .sort("date", Sort.DESCENDING)
            .limit(MAX_TEXT_MATCH_CANDIDATES)
            .findAll()

        val startTime = System.currentTimeMillis()
        val originalMessageRegex = parseTruncatedMessages(originalMessageText)
        val match = candidates.find { message ->
            val text = message.getText(false)
            originalMessageRegex.matches(text.trim()) || ReactionText.matchesQuote(text, originalMessageText)
        }
        Timber.d(
            "Scanned ${candidates.size} candidate emoji targets in " +
                    "${System.currentTimeMillis() - startTime}ms"
        )
        if (match != null) {
            Timber.d("Found match for reaction target: message ID ${match.id}")
            return match
        }

        Timber.w("No target message found for reaction text.")
        return null
    }

    private fun removeEmojiReaction(
        reactionMessage: Message,
        reaction: ParsedEmojiReaction,
        targetMessage: Message?,
        realm: Realm,
    ) {
        if (targetMessage == null) {
            Timber.w("Cannot remove emoji reaction from message ${reactionMessage.id}: no target message found")
        } else {
            val sender = ReactionSender.of(reactionMessage.isMe(), reactionMessage.address)
            val existingReaction = targetMessage.emojiReactions.find { candidate ->
                candidate.senderAddress == sender && ReactionText.sameEmoji(candidate.emoji, reaction.emoji)
            }

            if (existingReaction != null) {
                existingReaction.deleteFromRealm()
                Timber.d("Removed emoji reaction from message ${targetMessage.id}")
            } else {
                Timber.w("No existing emoji reaction found to remove from message ${targetMessage.id}")
            }
        }

        reactionMessage.isEmojiReaction = ReactionLifecycle.hideOnParse(
            reactionMessage.isMe(), targetMessage != null, ReactionText.isMarkerFormat(reactionMessage.getText(false))
        )
        if (reactionMessage.isEmojiReaction) realm.insertOrUpdate(reactionMessage)
    }

    override fun saveEmojiReaction(
        reactionMessage: Message,
        parsedReaction: ParsedEmojiReaction,
        targetMessage: Message?,
        realm: Realm,
    ) {
        // a failed own row stays a visible failed bubble with no chip
        if (!ReactionLifecycle.parseAllowed(reactionMessage.isMe(), reactionMessage.isFailedMessage())) return

        if (ReactionLifecycle.awaitsSend(
                reactionMessage.isMe(), reactionMessage.isSending(), isApplied(reactionMessage.id, realm)
            )
        ) return

        if (parsedReaction.isRemoval) {
            removeEmojiReaction(reactionMessage, parsedReaction, targetMessage, realm)
            return
        }

        // a re-parse of our own pending reaction must not add a second row (duplicate texts resolve elsewhere)
        if (reactionMessage.isMe() && reactionMessage.isEmojiReaction &&
            realm.where(EmojiReaction::class.java)
                .equalTo("reactionMessageId", reactionMessage.id)
                .equalTo("senderAddress", EmojiReaction.SELF_ADDRESS)
                .count() > 0
        ) return

        val reaction = EmojiReaction().apply {
            id = nextId(realm)
            reactionMessageId = reactionMessage.id
            senderAddress = ReactionSender.of(reactionMessage.isMe(), reactionMessage.address)
            emoji = parsedReaction.emoji
            originalMessageText = parsedReaction.originalMessage
            threadId = reactionMessage.threadId
        }
        realm.insertOrUpdate(reaction)

        reactionMessage.isEmojiReaction = ReactionLifecycle.hideOnParse(
            reactionMessage.isMe(), targetMessage != null, ReactionText.isMarkerFormat(reactionMessage.getText(false))
        )
        if (reactionMessage.isEmojiReaction) realm.insertOrUpdate(reactionMessage)

        if (targetMessage != null) {
            // Overwrite any previous reaction from this sender for this target (shadows have another sender)
            val priorFromSender = targetMessage.emojiReactions.filter { it.senderAddress == reaction.senderAddress }
            priorFromSender.forEach { it.deleteFromRealm() }

            targetMessage.emojiReactions.add(reaction)

            Timber.i("Saved emoji reaction to message ${targetMessage.id}")
        } else {
            Timber.w("No target message, cannot save emoji reaction from message ${reactionMessage.id}")
        }
    }

    /**
     * The next free reaction id. Message ids are a separate key space, so it comes from the stored reactions; call it
     * inside the write transaction that inserts the row, which Realm serialises across threads.
     */
    private fun nextId(realm: Realm): Long =
        (realm.where(EmojiReaction::class.java).max("id")?.toLong() ?: 0L) + 1

    /** True when a stored row (our own, or a shadow) records what reaction message [reactionMessageId] did. */
    private fun isApplied(reactionMessageId: Long, realm: Realm): Boolean =
        realm.where(EmojiReaction::class.java)
            .equalTo("reactionMessageId", reactionMessageId)
            .equalTo("senderAddress", EmojiReaction.SELF_ADDRESS)
            .count() > 0 ||
            realm.where(EmojiReaction::class.java)
                .equalTo("senderAddress", ReactionSender.shadowOf(reactionMessageId))
                .count() > 0

    override fun getOwnReaction(targetMessageId: Long): OwnReaction? =
        Realm.getDefaultInstance().use { realm ->
            realm.refresh()
            val target = realm.where(Message::class.java).equalTo("id", targetMessageId).findFirst()
                ?: return@use null
            val rows = target.emojiReactions.toList()
            val now = System.currentTimeMillis()

            fun pendingUntil(reactionMessageId: Long): Long =
                realm.where(Message::class.java).equalTo("id", reactionMessageId).findFirst()
                    ?.takeIf { it.isSending() && it.date > now }?.date ?: 0L

            fun shadowOf(reactionMessageId: Long) =
                rows.firstOrNull { it.senderAddress == ReactionSender.shadowOf(reactionMessageId) }

            rows.lastOrNull { it.senderAddress == EmojiReaction.SELF_ADDRESS }?.let { live ->
                return@use OwnReaction(
                    emoji = live.emoji,
                    reactionMessageId = live.reactionMessageId,
                    pendingUntilMs = pendingUntil(live.reactionMessageId),
                    pendingRemoval = false,
                    restoresTo = shadowOf(live.reactionMessageId)?.emoji,
                )
            }

            rows.filter { ReactionSender.isShadow(it.senderAddress) }
                .mapNotNull { shadow ->
                    ReactionSender.shadowOwner(shadow.senderAddress)?.let { owner -> owner to shadow }
                }
                .filter { (owner, _) ->
                    realm.where(Message::class.java).equalTo("id", owner).findFirst()?.isSending() == true
                }
                .maxByOrNull { (owner, _) -> owner }
                ?.let { (owner, shadow) ->
                    OwnReaction(
                        emoji = shadow.emoji,
                        reactionMessageId = owner,
                        pendingUntilMs = pendingUntil(owner),
                        pendingRemoval = true,
                        restoresTo = shadow.emoji,
                    )
                }
        }

    override fun applyOwnPending(
        reactionMessage: Message,
        reaction: ParsedEmojiReaction,
        target: Message,
        realm: Realm,
    ) {
        val shadowSender = ReactionSender.shadowOf(reactionMessage.id)
        val own = target.emojiReactions.filter { it.senderAddress == EmojiReaction.SELF_ADDRESS }
        if (reaction.isRemoval) {
            own.filter { ReactionText.sameEmoji(it.emoji, reaction.emoji) }
                .forEach { it.senderAddress = shadowSender }
        } else {
            own.forEach { it.senderAddress = shadowSender }
            val row = EmojiReaction().apply {
                id = nextId(realm)
                reactionMessageId = reactionMessage.id
                senderAddress = EmojiReaction.SELF_ADDRESS
                emoji = reaction.emoji
                originalMessageText = reaction.originalMessage
                threadId = reactionMessage.threadId
            }
            target.emojiReactions.add(realm.copyToRealm(row))
        }
        reactionMessage.isEmojiReaction = true
    }

    override fun settleOwn(
        reactionMessageId: Long,
        settlement: ReactionLifecycle.Settlement,
        realm: Realm,
    ) {
        val threadId = realm.where(Message::class.java).equalTo("id", reactionMessageId).findFirst()?.threadId
            ?: return
        val shadows = realm.where(EmojiReaction::class.java)
            .equalTo("senderAddress", ReactionSender.shadowOf(reactionMessageId))
            .equalTo("threadId", threadId)
            .findAll()
            .toList()
        if (!ReactionLifecycle.restoresShadows(settlement)) {
            shadows.forEach { it.deleteFromRealm() }
            return
        }
        realm.where(EmojiReaction::class.java)
            .equalTo("reactionMessageId", reactionMessageId)
            .equalTo("senderAddress", EmojiReaction.SELF_ADDRESS)
            .findAll()
            .deleteAllFromRealm()
        shadows.forEach { it.senderAddress = EmojiReaction.SELF_ADDRESS }
    }

    override fun deleteAndReparseAllEmojiReactions(realm: Realm, onProgress: (SyncRepository.SyncProgress) -> Unit) {
        val startTime = System.currentTimeMillis()

        realm.delete(EmojiReaction::class.java)
        realm.where(Message::class.java)
            .equalTo("isEmojiReaction", true)
            .findAll()
            .forEach { it.isEmojiReaction = false }

        val allMessages = realm.where(Message::class.java)
            .beginGroup()
                .beginGroup()
                    .equalTo("type", "sms")
                    .isNotEmpty("body")
                .endGroup()
                .or()
                .beginGroup()
                    .equalTo("type", "mms")
                    .notEqualTo("messageType", 130.toLong())
                    .isNotEmpty("parts.text")
                .endGroup()
            .endGroup()
            // parse oldest to newest to handle reactions & removals properly
            .sort("date", Sort.ASCENDING)
            .findAll()

        val max = allMessages?.count() ?: 0
        var progress = 0

        allMessages.forEach { message ->
            val text = message.getText(false)
            val parsedReaction = parseEmojiReaction(text)
            if (parsedReaction != null) {
                val targetMessage = findTargetMessage(
                    message.threadId,
                    parsedReaction.originalMessage,
                    realm,
                    message.date,
                )
                saveEmojiReaction(
                    message,
                    parsedReaction,
                    targetMessage,
                    realm,
                )
            }
            progress++
            // Update the progress every 25 messages, and then at completion
            // that way we don't spam the UI
            if (progress % 25 == 0 || progress == max) {
                onProgress(
                    SyncRepository.SyncProgress.ParsingEmojis(
                        max = max,
                        progress = progress,
                        indeterminate = false
                    )
                )
            }
        }

        val endTime = System.currentTimeMillis()
        Timber.d("Deleted and reparsed all emoji reactions in ${endTime - startTime}ms")
    }

}
