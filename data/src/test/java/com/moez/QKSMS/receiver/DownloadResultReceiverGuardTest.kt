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
package dev.octoshrimpy.quik.receiver

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards received MMS being dropped on API 36: the phone process fires the download result, so an
 * implicit broadcast to a non-exported runtime receiver is never delivered.
 */
class DownloadResultReceiverGuardTest {

    private fun downloadManagerSource(): String {
        val relative = "android-smsmms/src/main/java/com/android/mms/transaction/DownloadManager.java"
        return listOf(File(relative), File("../$relative")).first { it.isFile }.readText()
    }

    @Test fun downloadResultHasNoRuntimeReceiver() {
        assertFalse(downloadManagerSource().contains("registerReceiver"))
    }

    @Test fun downloadResultTargetsTheManifestReceiverExplicitly() {
        val source = downloadManagerSource()
        assertTrue(source.contains("BroadcastUtils.addClassName("))
        assertTrue(source.contains("download.getComponent() == null"))
    }

    private fun mmsSources(): List<File> {
        val relative = "src/main/java/com/moez/QKSMS/mms"
        return listOf(File(relative), File("data/$relative")).first { it.isDirectory }.listFiles()!!.toList()
    }

    @Test fun retriedDownloadsTargetTheManifestReceiverClass() {
        val source = mmsSources().first { it.name == "MmsDownloadManagerImpl.kt" }.readText()
        assertTrue(source.contains("Intent(context, MmsReceivedReceiver::class.java)"))
    }

    @Test fun downloadsNeverDeleteProviderConversations() {
        mmsSources().forEach { assertFalse(it.name, it.readText().contains("deleteConversations(")) }
    }
}
