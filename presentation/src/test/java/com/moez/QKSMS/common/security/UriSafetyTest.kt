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

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UriSafetyTest {

    private val own = setOf("app.comfysms.mmspart", "app.comfysms.MmsFileProvider", "app.comfysms.messagesText")

    @Test
    fun foreignContentAuthorityIsSafe() {
        assertTrue(UriSafety.isSafeIncomingAttachment("content", "com.android.providers.media.documents", own))
        assertTrue(UriSafety.isSafeIncomingAttachment("CONTENT", "media", own))
    }

    @Test
    fun ownAuthoritiesAreRejectedCaseInsensitively() {
        assertFalse(UriSafety.isSafeIncomingAttachment("content", "app.comfysms.mmspart", own))
        assertFalse(UriSafety.isSafeIncomingAttachment("content", "APP.COMFYSMS.MMSPART", own))
        assertFalse(UriSafety.isSafeIncomingAttachment("content", "app.comfysms.mmsfileprovider", own))
        assertFalse(UriSafety.isSafeIncomingAttachment("content", "app.comfysms.messagesText", own))
    }

    @Test
    fun ownAuthorityWithMixedCaseSetEntryIsRejected() {
        assertFalse(UriSafety.isSafeIncomingAttachment("content", "app.comfysms.mmsfileprovider", setOf("App.ComfySMS.MmsFileProvider")))
    }

    @Test
    fun nonContentSchemesAreRejected() {
        assertFalse(UriSafety.isSafeIncomingAttachment("file", "", own))
        assertFalse(UriSafety.isSafeIncomingAttachment("file", "media", own))
        assertFalse(UriSafety.isSafeIncomingAttachment("http", "example.com", own))
        assertFalse(UriSafety.isSafeIncomingAttachment("android.resource", "app.comfysms", own))
        assertFalse(UriSafety.isSafeIncomingAttachment(null, "media", own))
    }

    @Test
    fun missingAuthorityIsRejected() {
        assertFalse(UriSafety.isSafeIncomingAttachment("content", null, own))
    }

    @Test
    fun emptyOwnSetAcceptsAnyContentAuthority() {
        assertTrue(UriSafety.isSafeIncomingAttachment("content", "anything", emptySet()))
    }

    @Test
    fun traversalLookingAuthorityIsJustAForeignAuthority() {
        // The decision depends on scheme and authority only; path traversal in the path part is the provider's job
        assertTrue(UriSafety.isSafeIncomingAttachment("content", "media", own))
        assertFalse(UriSafety.isSafeIncomingAttachment("content", "app.comfysms.mmspart", own))
    }

}
