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

import android.content.Context
import android.net.Uri
import dev.octoshrimpy.quik.blocking.BlockingClient
import dev.octoshrimpy.quik.manager.MmsDownloadManager
import dev.octoshrimpy.quik.manager.NotificationManager
import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.repository.ConversationRepository
import dev.octoshrimpy.quik.repository.MessageRepository
import dev.octoshrimpy.quik.repository.SyncRepository
import javax.inject.Inject

/** Does nothing yet: downloads behave as they did before this interface existed. */
class MmsDownloadManagerImpl @Inject constructor(
    context: Context,
    syncRepo: SyncRepository,
    conversationRepo: ConversationRepository,
    messageRepo: MessageRepository,
    notificationManager: NotificationManager,
    blockingClient: BlockingClient
) : MmsDownloadManager {

    override fun onNotification(indUri: Uri, subId: Int) = Unit

    override fun retryNow(messageId: Long) = Unit

    override fun onDownloadFailed(indUri: Uri, subId: Int, attempt: Int, outcome: MmsDownloadPolicy.Outcome) = Unit

    override fun onDownloadStored(indContentId: Long) = Unit

    override fun onWatchdog(indUri: Uri, subId: Int, attempt: Int, stage: Int) = Unit
}
