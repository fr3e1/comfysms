/*
 * Copyright (C) 2026 ComfySMS contributors.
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
package dev.octoshrimpy.quik.feature.chatbackground

import java.security.MessageDigest

/**
 * Detects a reused thread id (L1): a per-chat background is stored with a hash of the thread's recipients and is
 * ignored and cleaned when the thread's current recipients hash differently. Only the hash is stored, never an address.
 */
object RecipientFingerprint {

    enum class Decision { KEEP, ADOPT, MISMATCH }

    /**
     * SHA-256 (hex) of the sorted, distinct, normalised addresses; null if there is no usable address.
     * Phone-like addresses keep their last 10 digits (so "+1 555 010 1234" equals "5550101234"); addresses with
     * letters (email, alphanumeric senders) are trimmed and lower-cased.
     */
    fun of(addresses: Collection<String>): String? {
        val normalised = addresses.mapNotNull { normalise(it) }.distinct().sorted()
        if (normalised.isEmpty()) return null
        val digest = MessageDigest.getInstance("SHA-256").digest(normalised.joinToString("\n").toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it.toInt() and 0xFF) }
    }

    /** current == null means the thread's recipients are unknown (not in Realm yet): keep what is stored. */
    fun decide(stored: String, current: String?): Decision = when {
        current == null -> Decision.KEEP
        stored.isEmpty() -> Decision.ADOPT
        stored == current -> Decision.KEEP
        else -> Decision.MISMATCH
    }

    private fun normalise(address: String): String? {
        val trimmed = address.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.any { it.isLetter() }) return trimmed.lowercase()
        val digits = trimmed.filter { it in '0'..'9' }
        return if (digits.isEmpty()) null else digits.takeLast(10)
    }
}
