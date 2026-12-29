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

import dev.octoshrimpy.quik.media.MmsDownloadPolicy
import dev.octoshrimpy.quik.media.MmsDownloadPolicy.Outcome
import dev.octoshrimpy.quik.mms.ReceiveMmsFlow.Status
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Test

class ReceiveMmsFlowTest {

    private class Fake : ReceiveMmsFlow.Steps<String> {
        val log = mutableListOf<String>()
        var retrieved: () -> Retrieved? = { Retrieved(0, true) }
        var stored: () -> Long? = { 5L }
        var synced: () -> String? = { "message" }
        var acknowledgeFails = false

        override fun read() = retrieved()
        var full = false
        override fun badBody() {
            log += "badBody"
        }
        override fun isStorageFull() = full
        override fun waitForSpace() {
            log += "wait"
        }
        override fun store() = stored().also { log += "store" }
        override fun sync(id: Long) = synced().also { log += "sync" }
        override fun onStored() {
            log += "stored"
        }
        override fun acknowledge() {
            if (acknowledgeFails) throw IOException()
            log += "ack"
        }
        override fun deliver(message: String) {
            log += "deliver"
        }
        override fun downloadFailed(outcome: Outcome) {
            log += "failed $outcome"
        }
        override fun deleteFile() {
            log += "delete"
        }
    }

    private val fake = Fake()
    private fun run(resultCode: Int = -1, previousRuns: Int = 0) =
        ReceiveMmsFlow(fake).run(resultCode, previousRuns)

    @Test fun storesBeforeAcknowledgingAndDeletesLast() {
        assertEquals(Status.DONE, run())
        assertEquals(listOf("store", "sync", "stored", "ack", "deliver", "delete"), fake.log)
    }

    @Test fun errorResultIsReportedWithoutReadingTheFile() {
        fake.retrieved = { error("must not read") }
        run(resultCode = 4)
        assertEquals(listOf("failed TRANSIENT", "delete"), fake.log)
    }

    @Test fun unreadableFileIsReported() {
        fake.retrieved = { null }
        run()
        fake.retrieved = { throw IOException() }
        run()
        assertEquals(List(2) { listOf("failed TRANSIENT", "delete") }.flatten(), fake.log)
    }

    @Test fun anythingThrownByParsingCountsAsAParseFailureAndCleansUp() {
        for (thrown in listOf(IllegalStateException(), OutOfMemoryError(), StackOverflowError())) {
            fake.log.clear()
            fake.retrieved = { throw thrown }
            assertEquals(Status.DONE, run())
            assertEquals(listOf("badBody", "failed TRANSIENT", "delete"), fake.log)
        }
    }

    @Test fun errorWhileStoringStillEndsInCleanup() {
        fake.stored = { throw OutOfMemoryError() }
        assertEquals(Status.DONE, run(previousRuns = 2))
        assertEquals(listOf("badBody", "failed TRANSIENT", "delete"), fake.log)
    }

    @Test fun errorRetrieveConfIsNotStored() {
        fake.retrieved = { Retrieved(0xE2, false) }
        run()
        fake.retrieved = { Retrieved(0xC0, false) }
        run()
        assertEquals(listOf("failed PERMANENT", "delete", "failed TRANSIENT", "delete"), fake.log)
    }

    @Test fun acceptedMessageWithoutPartsIsStored() {
        for (status in listOf(0, 0x80)) {
            fake.log.clear()
            fake.retrieved = { Retrieved(status, false) }
            assertEquals(Status.DONE, run())
            assertEquals(listOf("store", "sync", "stored", "ack", "deliver", "delete"), fake.log)
        }
    }

    @Test fun storeFailureKeepsTheFileForThreeRunsThenReports() {
        fake.stored = { null }
        assertEquals(Status.RETRY, run(previousRuns = 0))
        assertEquals(Status.RETRY, run(previousRuns = 1))
        assertEquals(Status.DONE, run(previousRuns = 2))
        assertEquals(listOf("store", "store", "store", "badBody", "failed TRANSIENT", "delete"), fake.log)
    }

    @Test fun fullStorageKeepsTheFileWithoutBurningDownloadRetries() {
        fake.stored = { null }
        fake.full = true
        for (runs in 0 until MmsDownloadPolicy.MAX_ATTEMPTS - 1) {
            fake.log.clear()
            assertEquals(Status.RETRY, run(previousRuns = runs))
            assertEquals(listOf("store", "wait"), fake.log)
        }
        fake.log.clear()
        assertEquals(Status.DONE, run(previousRuns = MmsDownloadPolicy.MAX_ATTEMPTS - 1))
        assertEquals(listOf("store", "failed TRANSIENT", "delete"), fake.log)
    }

    @Test fun syncFailureRetriesWithoutAcknowledging() {
        fake.synced = { throw IllegalStateException() }
        assertEquals(Status.RETRY, run())
        assertEquals(listOf("store"), fake.log)
    }

    @Test fun lastSyncFailureStillAcknowledgesTheStoredMessage() {
        fake.synced = { null }
        assertEquals(Status.DONE, run(previousRuns = 2))
        assertEquals(listOf("store", "sync", "stored", "ack", "delete"), fake.log)
    }

    @Test fun acknowledgeFailureDoesNotStopDelivery() {
        fake.acknowledgeFails = true
        assertEquals(Status.DONE, run())
        assertEquals(listOf("store", "sync", "stored", "deliver", "delete"), fake.log)
    }
}
