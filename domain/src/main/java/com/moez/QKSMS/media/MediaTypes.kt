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

import java.util.Locale

object MediaTypes {
    const val OCTET_STREAM = "application/octet-stream"
    const val SNIFF_BYTES = 16

    /**
     * Cut at the first `;`, trim, lowercase; `image/jpg` and `image/pjpeg` become `image/jpeg`.
     */
    private fun normalize(mimeType: String?): String {
        if (mimeType.isNullOrBlank()) return ""
        val cut = mimeType.substringBefore(';').trim().lowercase(Locale.ROOT)
        return when (cut) {
            "image/jpg", "image/pjpeg" -> "image/jpeg"
            else -> cut
        }
    }

    /**
     * True for null, blank, known generic octet streams and wildcard types after normalisation.
     */
    fun isGeneric(mimeType: String?): Boolean {
        val normalized = normalize(mimeType)
        return normalized.isBlank() ||
            normalized == OCTET_STREAM ||
            normalized == "application/octect-stream" ||
            normalized == "binary/octet-stream" ||
            normalized == "application/x-unknown" ||
            normalized.endsWith("/*")
    }

    /**
     * Magic-byte sniffing; never throws on short input, first match wins.
     */
    fun sniff(header: ByteArray): String? {
        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
        ) return "image/jpeg"
        if (header.size >= 4 &&
            header[0] == 0x89.toByte() && header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
        ) return "image/png"
        if (header.size >= 4 &&
            header[0] == 'G'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == '8'.code.toByte()
        ) return "image/gif"
        if (header.size >= 12 &&
            header[0] == 'R'.code.toByte() && header[1] == 'I'.code.toByte() &&
            header[2] == 'F'.code.toByte() && header[3] == 'F'.code.toByte() &&
            header[8] == 'W'.code.toByte() && header[9] == 'E'.code.toByte() &&
            header[10] == 'B'.code.toByte() && header[11] == 'P'.code.toByte()
        ) return "image/webp"
        if (header.size >= 2 && header[0] == 'B'.code.toByte() && header[1] == 'M'.code.toByte()) return "image/bmp"
        if (header.size >= 12 &&
            header[4] == 'f'.code.toByte() && header[5] == 't'.code.toByte() &&
            header[6] == 'y'.code.toByte() && header[7] == 'p'.code.toByte()
        ) {
            val b0 = header[8]
            val b1 = header[9]
            val b2 = header[10]
            val b3 = header[11]
            if (b0 == '3'.code.toByte() && b1 == 'g'.code.toByte() &&
                (b2 == 'p'.code.toByte() || b2 == '2'.code.toByte())
            ) return "video/3gpp"
            if (b0 == 'h'.code.toByte() && b1 == 'e'.code.toByte() && b2 == 'i'.code.toByte() &&
                (b3 == 'c'.code.toByte() || b3 == 'x'.code.toByte() || b3 == 'm'.code.toByte() || b3 == 's'.code.toByte())
            ) return "image/heic"
            if (b0 == 'h'.code.toByte() && b1 == 'e'.code.toByte() && b2 == 'v'.code.toByte() && b3 == 'c'.code.toByte()) return "image/heic"
            if (b0 == 'm'.code.toByte() && b1 == 'i'.code.toByte() && b2 == 'f'.code.toByte() && b3 == '1'.code.toByte()) return "image/heic"
            if (b0 == 'm'.code.toByte() && b1 == 's'.code.toByte() && b2 == 'f'.code.toByte() && b3 == '1'.code.toByte()) return "image/heic"
            if (b0 == 'a'.code.toByte() && b1 == 'v'.code.toByte() && b2 == 'i'.code.toByte() &&
                (b3 == 'f'.code.toByte() || b3 == 's'.code.toByte())
            ) return "image/avif"
            if (b0 == 'M'.code.toByte() && b1 == '4'.code.toByte() && b2 == 'A'.code.toByte() && b3 == ' '.code.toByte()) return "audio/mp4"
            if (b0 == 'q'.code.toByte() && b1 == 't'.code.toByte() && b2 == ' '.code.toByte() && b3 == ' '.code.toByte()) return "video/quicktime"
            return "video/mp4"
        }
        if (header.size >= 4 &&
            header[0] == 0x1A.toByte() && header[1] == 0x45.toByte() &&
            header[2] == 0xDF.toByte() && header[3] == 0xA3.toByte()
        ) return "video/webm"
        if (header.size >= 4 &&
            header[0] == 'O'.code.toByte() && header[1] == 'g'.code.toByte() &&
            header[2] == 'g'.code.toByte() && header[3] == 'S'.code.toByte()
        ) return "audio/ogg"
        if (header.size >= 3 &&
            header[0] == 'I'.code.toByte() && header[1] == 'D'.code.toByte() && header[2] == '3'.code.toByte()
        ) return "audio/mpeg"
        if (header.size >= 5 &&
            header[0] == '#'.code.toByte() && header[1] == '!'.code.toByte() &&
            header[2] == 'A'.code.toByte() && header[3] == 'M'.code.toByte() && header[4] == 'R'.code.toByte()
        ) return "audio/amr"
        if (header.size >= 4 &&
            header[0] == '%'.code.toByte() && header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() && header[3] == 'F'.code.toByte()
        ) return "application/pdf"
        return null
    }

    /**
     * MIME type from the extension of the last path segment; null when absent or unknown.
     */
    fun fromFileName(name: String?): String? {
        val segment = name?.split(Regex("[/\\\\]"))?.lastOrNull() ?: return null
        val dotIndex = segment.lastIndexOf('.')
        if (dotIndex < 0 || dotIndex == segment.lastIndex) return null
        val ext = segment.substring(dotIndex + 1).lowercase(Locale.ROOT)
        return when (ext) {
            "jpg", "jpeg", "jpe" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "avif" -> "image/avif"
            "heic", "heif" -> "image/heic"
            "mp4", "m4v" -> "video/mp4"
            "3gp", "3gpp", "3g2" -> "video/3gpp"
            "mov" -> "video/quicktime"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "m4a" -> "audio/mp4"
            "mp3" -> "audio/mpeg"
            "amr" -> "audio/amr"
            "ogg", "oga", "opus" -> "audio/ogg"
            "wav" -> "audio/x-wav"
            "aac" -> "audio/aac"
            "vcf" -> "text/x-vcard"
            "txt" -> "text/plain"
            "pdf" -> "application/pdf"
            else -> null
        }
    }

    /**
     * Normalised `declared` if not generic; else the sniff result; else the file-name result; else OCTET_STREAM.
     */
    fun resolve(declared: String?, fileName: String?, header: ByteArray? = null): String {
        val declaredNorm = normalize(declared)
        if (declaredNorm.isNotBlank() && !isGeneric(declaredNorm)) return declaredNorm
        if (header != null) {
            val sniffed = sniff(header)
            if (sniffed != null) return sniffed
        }
        return fromFileName(fileName) ?: OCTET_STREAM
    }

    /**
     * First extension for the normalised MIME type, without a dot; null when unknown.
     */
    fun extensionFor(mimeType: String): String? {
        return when (normalize(mimeType)) {
            "image/jpeg" -> "jpg"
            "image/png" -> "png"
            "image/gif" -> "gif"
            "image/webp" -> "webp"
            "image/bmp" -> "bmp"
            "image/heic", "image/heif" -> "heic"
            "image/avif" -> "avif"
            "video/mp4" -> "mp4"
            "video/3gpp", "audio/3gpp" -> "3gp"
            "video/quicktime" -> "mov"
            "video/webm" -> "webm"
            "video/x-matroska" -> "mkv"
            "audio/mp4" -> "m4a"
            "audio/mpeg" -> "mp3"
            "audio/amr" -> "amr"
            "audio/ogg" -> "ogg"
            "audio/x-wav", "audio/wav" -> "wav"
            "audio/aac" -> "aac"
            "text/x-vcard", "text/vcard" -> "vcf"
            "text/plain" -> "txt"
            "application/pdf" -> "pdf"
            else -> null
        }
    }

    /**
     * A safe `base.ext` from `name`, deduplicated case-insensitively against `usedBaseNames`.
     */
    fun uniqueFileName(name: String?, mimeType: String, usedBaseNames: Set<String>): String {
        val segment = name?.split(Regex("[/\\\\]"))?.lastOrNull() ?: ""
        var baseRaw = segment
        var originalExt: String? = null
        val dotIndex = segment.lastIndexOf('.')
        if (dotIndex >= 0 && dotIndex < segment.lastIndex) {
            val ext = segment.substring(dotIndex + 1)
            if (ext.length in 1..5 && ext.all { it in 'A'..'Z' || it in 'a'..'z' || it in '0'..'9' }) {
                originalExt = ext
                baseRaw = segment.substring(0, dotIndex)
            }
        }
        var base = baseRaw.map { c ->
            if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '_' || c == '-') c else '_'
        }.joinToString("").take(40)
        if (base.isBlank()) base = "file"
        val ext = extensionFor(mimeType) ?: originalExt ?: "bin"
        val used = usedBaseNames.map { it.lowercase(Locale.ROOT) }.toSet()
        var candidate = base
        var suffix = 2
        while (candidate.lowercase(Locale.ROOT) in used) {
            candidate = base + "_$suffix"
            suffix++
        }
        return "$candidate.$ext"
    }
}
