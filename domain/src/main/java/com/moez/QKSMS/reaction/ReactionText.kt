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
package dev.octoshrimpy.quik.reaction

/** Wire format of a reaction sent as plain text, in Google Messages' own SMS format (ADR-049). */
object ReactionText {
    const val HAIR_SPACE = '\u200a'
    const val ZWSP = '\u200b'            // brackets the emoji in an add
    const val ZWNJ = '\u200c'            // brackets the emoji in a removal
    const val OPEN_QUOTE = '“'
    const val CLOSE_QUOTE = '”'
    const val ELLIPSIS = '…'
    const val QUOTE_MAX_CHARS = 100      // UTF-16 units of the quote, ellipsis included
    const val MAX_BODY_CHARS = 126       // computed worst case: removal 22 + emoji 4 + quote 100

    // Moved VERBATIM (same Kotlin string literal, with \u escapes) from EmojiReactionRepositoryImpl at 0a9c9eb8.
    const val GOOGLE_ADDED_REGEX =
        "(?s)^\u200a[^\u200b\u200a]*\u200b([^\u200b]*)\u200b[^\u200b\u200a]*\u200a(.*)\u200a[^\u200b\u200a]*\u200a\\Z"
    const val GOOGLE_REMOVED_REGEX =
        "(?s)^\u200a[^\u200c\u200a]*\u200c([^\u200c]*)\u200c[^\u200c\u200a]*\u200a(.*)\u200a[^\u200c\u200a]*\u200a\\Z"

    private val addedRegex = Regex(GOOGLE_ADDED_REGEX)
    private val removedRegex = Regex(GOOGLE_REMOVED_REGEX)

    private const val ZWJ = '\u200d'
    private const val KEYCAP = '\u20e3'
    private const val SKIN_FIRST = 0x1F3FB
    private const val SKIN_LAST = 0x1F3FF
    private const val TAG_FIRST = 0xE0020
    private const val TAG_LAST = 0xE007F
    private const val RI_FIRST = 0x1F1E6
    private const val RI_LAST = 0x1F1FF

    private fun isRemovedFromQuote(c: Char): Boolean = when {
        c == HAIR_SPACE || c == ZWSP || c == ZWNJ || c == '\ufeff' || c == '\ufffc' || c == '\u007F' -> true
        c in '\u202a'..'\u202e' -> true
        c in '\u2066'..'\u2069' -> true
        c < ' ' -> c != '\t' && c != '\n' && c != '\r'
        else -> false
    }

    fun sanitizeQuote(text: String): String = text.filterNot(::isRemovedFromQuote)

    private fun isRegionalIndicator(cp: Int) = cp in RI_FIRST..RI_LAST

    private fun safeCut(s: String, i: Int): Boolean {
        val c = s[i]
        if (Character.isLowSurrogate(c)) return false
        if (c == ZWJ || s[i - 1] == ZWJ) return false
        if (c in '\ufe00'..'\ufe0f' || c == KEYCAP) return false
        val cp = Character.codePointAt(s, i)
        when (Character.getType(cp).toByte()) {
            Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK -> return false
        }
        if (cp in SKIN_FIRST..SKIN_LAST || cp in TAG_FIRST..TAG_LAST) return false
        if (isRegionalIndicator(cp) && isRegionalIndicator(Character.codePointBefore(s, i))) return false
        return true
    }

    fun truncateQuote(sanitized: String): String {
        val s = sanitized
        if (s.length <= QUOTE_MAX_CHARS) return s
        var i = QUOTE_MAX_CHARS - 1
        while (i > 0 && !safeCut(s, i)) i--
        if (i == 0) {
            i = QUOTE_MAX_CHARS - 1
            if (Character.isLowSurrogate(s[i])) i -= 1
            var r = 0
            var j = i
            while (j > 0 && isRegionalIndicator(Character.codePointBefore(s, j))) {
                r++
                j -= 2
            }
            if (r % 2 == 1) i -= 2
        }
        return s.substring(0, i) + ELLIPSIS
    }

    fun quoteFor(messageText: String): String? {
        val sanitized = sanitizeQuote(messageText)
        return if (sanitized.isBlank()) null else truncateQuote(sanitized)
    }

    fun isValidEmoji(emoji: String): Boolean = emoji in ReactionEmojis.ALL

    fun build(emoji: String, messageText: String, isRemoval: Boolean = false): String? {
        if (!isValidEmoji(emoji)) return null
        val q = quoteFor(messageText) ?: return null
        val tail = "$OPEN_QUOTE$HAIR_SPACE$q$HAIR_SPACE$CLOSE_QUOTE$HAIR_SPACE"
        return if (isRemoval) "${HAIR_SPACE}Removed $ZWNJ$emoji$ZWNJ from $tail"
        else "$HAIR_SPACE$ZWSP$emoji$ZWSP to $tail"
    }

    fun isMarkerFormat(body: String): Boolean = addedRegex.find(body) != null || removedRegex.find(body) != null

    fun looksLikeReaction(text: String): Boolean = isMarkerFormat(text)

    private fun strip(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val cp = s.codePointAt(i)
            if (cp != 0xFE0E && cp != 0xFE0F && cp !in SKIN_FIRST..SKIN_LAST) sb.appendCodePoint(cp)
            i += Character.charCount(cp)
        }
        return sb.toString()
    }

    fun sameEmoji(a: String, b: String): Boolean = strip(a) == strip(b)

    fun matchesQuote(candidateText: String, quote: String): Boolean {
        val c = sanitizeQuote(candidateText)
        if (c == quote) return true
        if (quote.endsWith(ELLIPSIS)) {
            val p = quote.dropLast(1)
            return c.length > p.length && c.startsWith(p)
        }
        return false
    }
}
