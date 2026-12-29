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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class MmsSendErrorTest {

    @Test
    fun kindOfNonMmsCodeZeroIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(false, 0))
    }

    @Test
    fun kindOfNonMmsNoConnectionCodeIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(false, 3))
    }

    @Test
    fun kindOfNonMmsDataOffCodeIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(false, 11))
    }

    @Test
    fun kindOfNonMmsTooLargeCodeIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(false, 9001))
    }

    @Test
    fun kindOfNonMmsBuildFailedIsNotBuilt() {
        assertEquals(MmsSendError.Kind.NOT_BUILT, MmsSendError.kindOf(false, 9002))
    }

    @Test
    fun kindOfNonMmsTimeoutIsTimeout() {
        assertEquals(MmsSendError.Kind.TIMEOUT, MmsSendError.kindOf(false, 9003))
    }

    @Test
    fun kindOfNonMmsRejectedCodeIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(false, 9004))
    }

    @Test
    fun kindOfNonMmsNegativeCodeIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(false, -1))
    }

    @Test
    fun kindOfMmsCodeThreeIsNoConnection() {
        assertEquals(MmsSendError.Kind.NO_CONNECTION, MmsSendError.kindOf(true, 3))
    }

    @Test
    fun kindOfMmsCodeEightIsNoConnection() {
        assertEquals(MmsSendError.Kind.NO_CONNECTION, MmsSendError.kindOf(true, 8))
    }

    @Test
    fun kindOfMmsCodeElevenIsDataOff() {
        assertEquals(MmsSendError.Kind.DATA_OFF, MmsSendError.kindOf(true, 11))
    }

    @Test
    fun kindOfMmsCodeFourIsCarrier() {
        assertEquals(MmsSendError.Kind.NO_CONNECTION, MmsSendError.kindOf(true, 4))
    }

    @Test
    fun kindOfMmsCode9004IsCarrier() {
        assertEquals(MmsSendError.Kind.CARRIER, MmsSendError.kindOf(true, 9004))
    }

    @Test
    fun kindOfMmsCodeTwoIsSetup() {
        assertEquals(MmsSendError.Kind.SETUP, MmsSendError.kindOf(true, 2))
    }

    @Test
    fun kindOfMmsCodeSevenIsSetup() {
        assertEquals(MmsSendError.Kind.SETUP, MmsSendError.kindOf(true, 7))
    }

    @Test
    fun kindOfMmsCodeTwelveIsSetup() {
        assertEquals(MmsSendError.Kind.SETUP, MmsSendError.kindOf(true, 12))
    }

    @Test
    fun kindOfMmsCodeNineIsSim() {
        assertEquals(MmsSendError.Kind.SIM, MmsSendError.kindOf(true, 9))
    }

    @Test
    fun kindOfMmsCodeTenIsSim() {
        assertEquals(MmsSendError.Kind.SIM, MmsSendError.kindOf(true, 10))
    }

    @Test
    fun kindOfMmsCodeThirteenIsTooLarge() {
        assertEquals(MmsSendError.Kind.TOO_LARGE, MmsSendError.kindOf(true, 13))
    }

    @Test
    fun kindOfMmsCode9001IsTooLarge() {
        assertEquals(MmsSendError.Kind.TOO_LARGE, MmsSendError.kindOf(true, 9001))
    }

    @Test
    fun kindOfMmsCode9002IsNotBuilt() {
        assertEquals(MmsSendError.Kind.NOT_BUILT, MmsSendError.kindOf(true, 9002))
    }

    @Test
    fun kindOfMmsCode9003IsTimeout() {
        assertEquals(MmsSendError.Kind.TIMEOUT, MmsSendError.kindOf(true, 9003))
    }

    @Test
    fun kindOfMmsCodeZeroIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(true, 0))
    }

    @Test
    fun kindOfMmsCodeOneIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(true, 1))
    }

    @Test
    fun kindOfMmsCode100IsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(true, 100))
    }

    @Test
    fun kindOfMmsNegativeCodeIsUnknown() {
        assertEquals(MmsSendError.Kind.UNKNOWN, MmsSendError.kindOf(true, -5))
    }

    @Test
    fun isAccepted0x80IsTrue() {
        assertTrue(MmsSendError.isAccepted(0x80))
    }

    @Test
    fun isAcceptedZeroIsTrue() {
        assertTrue(MmsSendError.isAccepted(0))
    }

    @Test
    fun isAcceptedOneIsFalse() {
        assertFalse(MmsSendError.isAccepted(1))
    }

    @Test
    fun isAccepted0x81IsFalse() {
        assertFalse(MmsSendError.isAccepted(0x81))
    }

    @Test
    fun isAcceptedMinusOneIsFalse() {
        assertFalse(MmsSendError.isAccepted(-1))
    }

    @Test
    fun isAccepted0x82IsFalse() {
        assertFalse(MmsSendError.isAccepted(0x82))
    }
}
