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
package dev.octoshrimpy.quik.common.security

object ExternalIntentPolicy {

    const val SHARE_ALIAS_CLASS = "dev.octoshrimpy.quik.feature.compose.ComposeShareAlias"

    /** Extras that only our own components may set. Order matters: the empty default of each is listed in this order. */
    val INTERNAL_EXTRAS: List<String> = listOf(
        "threadId", "query", "mode", "subscriptionId", "sendAsGroup", "scheduleDateTime")

    const val MAX_SHARED_TEXT_CHARS = 10_000
    const val MAX_EXTERNAL_ATTACHMENTS = 10
    const val MAX_EXTERNAL_RECIPIENTS = 20

    /** An intent is external when it arrived through the exported share alias. */
    fun isExternal(componentClassName: String?): Boolean = componentClassName == SHARE_ALIAS_CLASS

}
