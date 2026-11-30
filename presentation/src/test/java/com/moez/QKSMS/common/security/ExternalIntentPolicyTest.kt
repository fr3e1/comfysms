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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalIntentPolicyTest {

    @Test
    fun shareAliasIsExternal() {
        assertTrue(ExternalIntentPolicy.isExternal("dev.octoshrimpy.quik.feature.compose.ComposeShareAlias"))
        assertEquals("dev.octoshrimpy.quik.feature.compose.ComposeShareAlias", ExternalIntentPolicy.SHARE_ALIAS_CLASS)
    }

    @Test
    fun otherComponentsAndNullAreNotExternal() {
        assertFalse(ExternalIntentPolicy.isExternal(null))
        assertFalse(ExternalIntentPolicy.isExternal(""))
        assertFalse(ExternalIntentPolicy.isExternal("dev.octoshrimpy.quik.feature.compose.ComposeActivity"))
        assertFalse(ExternalIntentPolicy.isExternal("dev.octoshrimpy.quik.feature.compose.composeshareAlias"))
    }

    @Test
    fun internalExtrasKeepContractOrder() {
        assertEquals(
            listOf("threadId", "query", "mode", "subscriptionId", "sendAsGroup", "scheduleDateTime"),
            ExternalIntentPolicy.INTERNAL_EXTRAS)
    }

    @Test
    fun maxSharedTextIs10k() {
        assertEquals(10_000, ExternalIntentPolicy.MAX_SHARED_TEXT_CHARS)
    }

    @Test
    fun externalLimits() {
        assertEquals(10, ExternalIntentPolicy.MAX_EXTERNAL_ATTACHMENTS)
        assertEquals(20, ExternalIntentPolicy.MAX_EXTERNAL_RECIPIENTS)
    }

}
