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

import dev.octoshrimpy.quik.media.MediaTypes
import java.util.Locale

/** MIME type of a stored MMS part; senders often declare media as a generic type. */
object PartType {
    /** [header] is only called when neither the declared type nor the file name says what the part is. */
    fun of(declared: String?, fileName: String?, header: () -> ByteArray?): String {
        val raw = declared ?: "*/*"
        val base = raw.substringBefore(';').trim().lowercase(Locale.ROOT)
        if (base.startsWith("text/") || base == "application/smil") return raw

        val resolved = MediaTypes.resolve(declared, fileName)
        if (resolved != MediaTypes.OCTET_STREAM) return resolved
        return header()?.let(MediaTypes::sniff) ?: raw
    }
}
