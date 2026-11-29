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

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri

object UriSafety {

    /**
     * True only for a content:// Uri with an authority that does not belong to this app. Rejects file://, other
     * schemes, missing authorities and our own providers (which could expose private data).
     */
    fun isSafeIncomingAttachment(scheme: String?, authority: String?, ownAuthorities: Set<String>): Boolean {
        if (scheme == null || !scheme.equals("content", ignoreCase = true)) return false
        if (authority == null) return false
        return authority.lowercase() !in ownAuthorities.map { it.lowercase() }
    }

}

/**
 * Android wrapper: own authorities are those of this package's providers (split on ';') plus the ones the app
 * hands out itself.
 */
fun UriSafety.isSafeIncomingAttachment(uri: Uri, context: Context): Boolean {
    val packageName = context.packageName
    val own = mutableSetOf("$packageName.mmspart", "$packageName.messagesText", "$packageName.MmsFileProvider")
    try {
        val info = context.packageManager.getPackageInfo(packageName, PackageManager.GET_PROVIDERS)
        info.providers?.forEach { provider ->
            provider.authority?.split(';')?.filter { it.isNotEmpty() }?.let { own.addAll(it) }
        }
    } catch (e: PackageManager.NameNotFoundException) {
        // Our own package always exists; the fixed authorities above still apply
    }
    return isSafeIncomingAttachment(uri.scheme, uri.authority, own)
}
