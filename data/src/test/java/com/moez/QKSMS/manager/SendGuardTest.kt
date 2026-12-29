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
package dev.octoshrimpy.quik.manager

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source guards for the send path, which needs a device to run. */
class SendGuardTest {

    private fun source(path: String) = File("src/main/java/com/moez/QKSMS/$path").readText()

    @Test fun theMutableSendResultNamesItsReceiver() {
        val transaction = source("manager/QkTransaction.kt")
        assertEquals(1, Regex("PendingIntent\\.FLAG_MUTABLE").findAll(transaction).count())
        assertTrue(transaction.contains("requireNotNull(sentIntent.component)"))
        assertTrue(source("repository/MessageRepositoryImpl.kt")
            .contains("Intent(context, MessageSentReceiver::class.java)"))
    }

    @Test fun theWatchdogIsSetBeforeTheHandOver() {
        val handOver = source("repository/MessageRepositoryImpl.kt").substringAfter("private fun handOver(")
        assertTrue(handOver.indexOf("MmsSendWatchdogWorker.schedule(") in 0 until
                handOver.indexOf("QkTransaction.sendMessage("))
    }
}
