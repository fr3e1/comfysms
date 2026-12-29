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
package dev.octoshrimpy.quik.media

import org.junit.Test
import org.junit.Assert.assertEquals

class MmsDownloadPolicyTest {

    @Test
    fun stateOfOtherTypeDownloadingStatusIsNone() {
        assertEquals(MmsDownloadPolicy.State.NONE, MmsDownloadPolicy.stateOf(128, 0x81))
    }

    @Test
    fun stateOfOtherTypeGoneStatusIsNone() {
        assertEquals(MmsDownloadPolicy.State.NONE, MmsDownloadPolicy.stateOf(131, 0x87))
    }

    @Test
    fun stateOfNotificationIndDownloadingIsDownloading() {
        assertEquals(MmsDownloadPolicy.State.DOWNLOADING, MmsDownloadPolicy.stateOf(130, 0x81))
    }

    @Test
    fun stateOfNotificationIndGoneIsGone() {
        assertEquals(MmsDownloadPolicy.State.GONE, MmsDownloadPolicy.stateOf(130, 0x87))
    }

    @Test
    fun stateOfNotificationIndFailedStatusIsFailed() {
        assertEquals(MmsDownloadPolicy.State.FAILED, MmsDownloadPolicy.stateOf(130, 0x82))
    }

    @Test
    fun stateOfNotificationIndZeroStatusIsFailed() {
        assertEquals(MmsDownloadPolicy.State.FAILED, MmsDownloadPolicy.stateOf(130, 0))
    }

    @Test
    fun outcomeOfResultMinusOneIsOk() {
        assertEquals(MmsDownloadPolicy.Outcome.OK, MmsDownloadPolicy.outcomeOfResult(-1))
    }

    @Test
    fun outcomeOfResultZeroIsTransient() {
        assertEquals(MmsDownloadPolicy.Outcome.TRANSIENT, MmsDownloadPolicy.outcomeOfResult(0))
    }

    @Test
    fun outcomeOfResultCarrierDisabledIsTransient() {
        assertEquals(MmsDownloadPolicy.Outcome.TRANSIENT, MmsDownloadPolicy.outcomeOfResult(12))
    }

    @Test
    fun outcomeOfResultPositiveIsTransient() {
        assertEquals(MmsDownloadPolicy.Outcome.TRANSIENT, MmsDownloadPolicy.outcomeOfResult(100))
    }

    @Test
    fun outcomeOfResultNegativeOtherIsTransient() {
        assertEquals(MmsDownloadPolicy.Outcome.TRANSIENT, MmsDownloadPolicy.outcomeOfResult(-2))
    }

    @Test
    fun outcomeOfRetrieveHighStatusWithContentIsOk() {
        assertEquals(MmsDownloadPolicy.Outcome.OK, MmsDownloadPolicy.outcomeOfRetrieve(0xE0, true))
    }

    @Test
    fun outcomeOfRetrieveZeroStatusWithContentIsOk() {
        assertEquals(MmsDownloadPolicy.Outcome.OK, MmsDownloadPolicy.outcomeOfRetrieve(0, true))
    }

    @Test
    fun outcomeOfRetrieveMaxStatusWithContentIsOk() {
        assertEquals(MmsDownloadPolicy.Outcome.OK, MmsDownloadPolicy.outcomeOfRetrieve(0xFF, true))
    }

    @Test
    fun outcomeOfRetrieveLowPermanentStatusWithoutContentIsPermanent() {
        assertEquals(MmsDownloadPolicy.Outcome.PERMANENT, MmsDownloadPolicy.outcomeOfRetrieve(0xE0, false))
    }

    @Test
    fun outcomeOfRetrieveHighPermanentStatusWithoutContentIsPermanent() {
        assertEquals(MmsDownloadPolicy.Outcome.PERMANENT, MmsDownloadPolicy.outcomeOfRetrieve(0xFF, false))
    }

    @Test
    fun outcomeOfRetrieveJustBelowPermanentRangeIsTransient() {
        assertEquals(MmsDownloadPolicy.Outcome.TRANSIENT, MmsDownloadPolicy.outcomeOfRetrieve(0xDF, false))
    }

    @Test
    fun outcomeOfRetrieveZeroStatusWithoutContentIsTransient() {
        assertEquals(MmsDownloadPolicy.Outcome.TRANSIENT, MmsDownloadPolicy.outcomeOfRetrieve(0, false))
    }

    @Test
    fun outcomeOfRetrieveDownloadingStatusWithoutContentIsTransient() {
        assertEquals(MmsDownloadPolicy.Outcome.TRANSIENT, MmsDownloadPolicy.outcomeOfRetrieve(0x80, false))
    }

    @Test
    fun decidePermanentOutcomeGivesUpGone() {
        assertEquals(
            MmsDownloadPolicy.Decision.GiveUp(true),
            MmsDownloadPolicy.decide(0, 0, 0, MmsDownloadPolicy.Outcome.PERMANENT)
        )
    }

    @Test
    fun decidePermanentOutcomeGivesUpGoneEvenWhenExpired() {
        assertEquals(
            MmsDownloadPolicy.Decision.GiveUp(true),
            MmsDownloadPolicy.decide(0, 100, 50, MmsDownloadPolicy.Outcome.PERMANENT)
        )
    }

    @Test
    fun decideExpiredGivesUpGone() {
        assertEquals(
            MmsDownloadPolicy.Decision.GiveUp(true),
            MmsDownloadPolicy.decide(0, 100_000, 100_000, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideExpiredBeforeMaxAttemptsGivesUpGone() {
        assertEquals(
            MmsDownloadPolicy.Decision.GiveUp(true),
            MmsDownloadPolicy.decide(30, 100_000, 100_000, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideJustBeforeExpiryRetries() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(60_000L),
            MmsDownloadPolicy.decide(0, 39_999, 100_000, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideMaxAttemptsGivesUpNotGone() {
        assertEquals(
            MmsDownloadPolicy.Decision.GiveUp(false),
            MmsDownloadPolicy.decide(30, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideOneBelowMaxAttemptsRetries() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(60_000L),
            MmsDownloadPolicy.decide(29, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideAttemptZeroRetriesAfterOneMinute() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(60_000L),
            MmsDownloadPolicy.decide(0, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideAttemptOneRetriesAfterOneMinute() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(60_000L),
            MmsDownloadPolicy.decide(1, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideAttemptTwoRetriesAfterFiveMinutes() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(300_000L),
            MmsDownloadPolicy.decide(2, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideAttemptThreeRetriesAfterFifteenMinutes() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(900_000L),
            MmsDownloadPolicy.decide(3, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideAttemptFourRetriesAfterSixtyMinutes() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(3_600_000L),
            MmsDownloadPolicy.decide(4, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideAttemptFiveRetriesAfter180Minutes() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(10_800_000L),
            MmsDownloadPolicy.decide(5, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideAttemptManyRetriesAfter180Minutes() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(10_800_000L),
            MmsDownloadPolicy.decide(100, 0, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideOkOutcomeTreatedAsTransient() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(60_000L),
            MmsDownloadPolicy.decide(0, 0, 0, MmsDownloadPolicy.Outcome.OK)
        )
    }

    @Test
    fun decideClampToExpiryPositiveDelay() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(240_000L),
            MmsDownloadPolicy.decide(2, 0, 300_000, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideClampJustAboveBaseDelayRetriesFull() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(300_000L),
            MmsDownloadPolicy.decide(2, 0, 300_001, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideClampZeroDelayGivesUpNotGone() {
        assertEquals(
            MmsDownloadPolicy.Decision.GiveUp(false),
            MmsDownloadPolicy.decide(2, 0, 60_000, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideClampNegativeDelayGivesUpNotGone() {
        assertEquals(
            MmsDownloadPolicy.Decision.GiveUp(false),
            MmsDownloadPolicy.decide(2, 0, 59_999, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }

    @Test
    fun decideNoExpiryNeverExpires() {
        assertEquals(
            MmsDownloadPolicy.Decision.Retry(60_000L),
            MmsDownloadPolicy.decide(0, 5_000_000, 0, MmsDownloadPolicy.Outcome.TRANSIENT)
        )
    }
}
