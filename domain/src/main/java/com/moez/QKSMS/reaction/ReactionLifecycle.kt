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

object ReactionLifecycle {
    enum class Settlement { SENT, CANCELLED, FAILED }

    fun parseAllowed(isMe: Boolean, isFailed: Boolean): Boolean = !(isMe && isFailed)

    fun hideOnParse(isMe: Boolean, hasTarget: Boolean, isMarkerFormat: Boolean): Boolean =
        hasTarget || (isMe && isMarkerFormat)

    fun restoresShadows(s: Settlement): Boolean = s != Settlement.SENT

    /**
     * True for an own reaction message not confirmed sent and not applied by the send path: a row left behind by
     * a failed send, or one a resync found still in the outbox. It gets no chip until it is sent.
     */
    fun awaitsSend(isMe: Boolean, isSending: Boolean, isApplied: Boolean): Boolean = isMe && isSending && !isApplied

    /** The result of [block]; null when it throws, after [discard] has removed what was created for it. */
    inline fun <T> orDiscard(discard: (Exception) -> Unit, block: () -> T): T? =
        try {
            block()
        } catch (e: Exception) {
            discard(e)
            null
        }
}
