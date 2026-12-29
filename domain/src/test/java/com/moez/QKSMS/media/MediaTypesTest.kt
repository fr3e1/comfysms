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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaTypesTest {

    private fun bytes(vararg values: Int): ByteArray = values.map { it.toByte() }.toTypedArray()

    @Test
    fun octetStreamConstant() { assertEquals("application/octet-stream", MediaTypes.OCTET_STREAM) }

    @Test
    fun sniffBytesConstant() { assertEquals(16, MediaTypes.SNIFF_BYTES) }

    // ---- isGeneric ----

    @Test
    fun isGenericNull() { assertTrue(MediaTypes.isGeneric(null)) }

    @Test
    fun isGenericEmptyString() { assertTrue(MediaTypes.isGeneric("")) }

    @Test
    fun isGenericBlank() { assertTrue(MediaTypes.isGeneric("   ")) }

    @Test
    fun isGenericOctetStream() { assertTrue(MediaTypes.isGeneric("application/octet-stream")) }

    @Test
    fun isGenericOctectStream() { assertTrue(MediaTypes.isGeneric("application/octect-stream")) }

    @Test
    fun isGenericBinaryOctetStream() { assertTrue(MediaTypes.isGeneric("binary/octet-stream")) }

    @Test
    fun isGenericXUnknown() { assertTrue(MediaTypes.isGeneric("application/x-unknown")) }

    @Test
    fun isGenericWildcardImage() { assertTrue(MediaTypes.isGeneric("image/*")) }

    @Test
    fun isGenericWildcardApplication() { assertTrue(MediaTypes.isGeneric("application/*")) }

    @Test
    fun isGenericCaseInsensitive() { assertTrue(MediaTypes.isGeneric("APPLICATION/OCTET-STREAM")) }

    @Test
    fun isGenericWithParameters() { assertTrue(MediaTypes.isGeneric("image/*; charset=binary")) }

    @Test
    fun isGenericNotJpeg() { assertFalse(MediaTypes.isGeneric("image/jpeg")) }

    @Test
    fun isGenericNotPng() { assertFalse(MediaTypes.isGeneric("image/png")) }

    @Test
    fun isGenericNotTextPlain() { assertFalse(MediaTypes.isGeneric("text/plain")) }

    @Test
    fun isGenericJpgNormalizesToJpeg() { assertFalse(MediaTypes.isGeneric("image/jpg")) }

    @Test
    fun isGenericPjpegNormalizesToJpeg() { assertFalse(MediaTypes.isGeneric("image/pjpeg")) }

    // ---- sniff ----

    @Test
    fun sniffJpeg() { assertEquals("image/jpeg", MediaTypes.sniff(bytes(0xFF, 0xD8, 0xFF))) }

    @Test
    fun sniffPng() { assertEquals("image/png", MediaTypes.sniff(bytes(0x89, 0x50, 0x4E, 0x47))) }

    @Test
    fun sniffPngTooShort() { assertNull(MediaTypes.sniff(bytes(0x89, 0x50, 0x4E))) }

    @Test
    fun sniffGif() { assertEquals("image/gif", MediaTypes.sniff("GIF8".toByteArray())) }

    @Test
    fun sniffWebp() {
        val header = bytes('R'.code, 'I'.code, 'F'.code, 'F'.code, 0, 0, 0, 0, 'W'.code, 'E'.code, 'B'.code, 'P'.code)
        assertEquals("image/webp", MediaTypes.sniff(header))
    }

    @Test
    fun sniffWebpTooShort() {
        val header = bytes('R'.code, 'I'.code, 'F'.code, 'F'.code, 0, 0, 0, 0, 'W'.code, 'E'.code, 'B'.code)
        assertNull(MediaTypes.sniff(header))
    }

    @Test
    fun sniffBmp() { assertEquals("image/bmp", MediaTypes.sniff(bytes('B'.code, 'M'.code))) }

    @Test
    fun sniff3gp() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, '3'.code, 'g'.code, 'p'.code, ' '.code)
        assertEquals("video/3gpp", MediaTypes.sniff(header))
    }

    @Test
    fun sniff3g2() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, '3'.code, 'g'.code, '2'.code, ' '.code)
        assertEquals("video/3gpp", MediaTypes.sniff(header))
    }

    @Test
    fun sniffFtypTooShort() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, '3'.code, 'g'.code, 'p'.code)
        assertNull(MediaTypes.sniff(header))
    }

    @Test
    fun sniffHeic() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'h'.code, 'e'.code, 'i'.code, 'c'.code)
        assertEquals("image/heic", MediaTypes.sniff(header))
    }

    @Test
    fun sniffHeix() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'h'.code, 'e'.code, 'i'.code, 'x'.code)
        assertEquals("image/heic", MediaTypes.sniff(header))
    }

    @Test
    fun sniffHevc() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'h'.code, 'e'.code, 'v'.code, 'c'.code)
        assertEquals("image/heic", MediaTypes.sniff(header))
    }

    @Test
    fun sniffHeim() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'h'.code, 'e'.code, 'i'.code, 'm'.code)
        assertEquals("image/heic", MediaTypes.sniff(header))
    }

    @Test
    fun sniffHeis() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'h'.code, 'e'.code, 'i'.code, 's'.code)
        assertEquals("image/heic", MediaTypes.sniff(header))
    }

    @Test
    fun sniffMif1() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'm'.code, 'i'.code, 'f'.code, '1'.code)
        assertEquals("image/heic", MediaTypes.sniff(header))
    }

    @Test
    fun sniffMsf1() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'm'.code, 's'.code, 'f'.code, '1'.code)
        assertEquals("image/heic", MediaTypes.sniff(header))
    }

    @Test
    fun sniffAvif() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'a'.code, 'v'.code, 'i'.code, 'f'.code)
        assertEquals("image/avif", MediaTypes.sniff(header))
    }

    @Test
    fun sniffAvis() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'a'.code, 'v'.code, 'i'.code, 's'.code)
        assertEquals("image/avif", MediaTypes.sniff(header))
    }

    @Test
    fun sniffM4a() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'M'.code, '4'.code, 'A'.code, ' '.code)
        assertEquals("audio/mp4", MediaTypes.sniff(header))
    }

    @Test
    fun sniffQt() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'q'.code, 't'.code, ' '.code, ' '.code)
        assertEquals("video/quicktime", MediaTypes.sniff(header))
    }

    @Test
    fun sniffFtypOtherBrand() {
        val header = bytes(0, 0, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code, 'i'.code, 's'.code, 'o'.code, 'm'.code)
        assertEquals("video/mp4", MediaTypes.sniff(header))
    }

    @Test
    fun sniffWebm() { assertEquals("video/webm", MediaTypes.sniff(bytes(0x1A, 0x45, 0xDF, 0xA3))) }

    @Test
    fun sniffOgg() { assertEquals("audio/ogg", MediaTypes.sniff("OggS".toByteArray())) }

    @Test
    fun sniffId3() { assertEquals("audio/mpeg", MediaTypes.sniff("ID3".toByteArray())) }

    @Test
    fun sniffAmr() { assertEquals("audio/amr", MediaTypes.sniff("#!AMR".toByteArray())) }

    @Test
    fun sniffPdf() { assertEquals("application/pdf", MediaTypes.sniff("%PDF".toByteArray())) }

    @Test
    fun sniffUnknown() { assertNull(MediaTypes.sniff(bytes(0, 0, 0, 0, 0, 0, 0, 0))) }

    @Test
    fun sniffEmpty() { assertNull(MediaTypes.sniff(byteArrayOf())) }

    @Test
    fun sniffShortInputDoesNotThrow() { assertNull(MediaTypes.sniff(bytes(0xFF, 0xD8))) }

    @Test
    fun sniffFirstMatchBmpBeforeFtyp() {
        val header = bytes(
            'B'.code, 'M'.code, 0, 0, 'f'.code, 't'.code, 'y'.code, 'p'.code,
            'i'.code, 's'.code, 'o'.code, 'm'.code
        )
        assertEquals("image/bmp", MediaTypes.sniff(header))
    }

    // ---- fromFileName ----

    @Test
    fun fromFileNameJpg() { assertEquals("image/jpeg", MediaTypes.fromFileName("image.jpg")) }

    @Test
    fun fromFileNameJpeg() { assertEquals("image/jpeg", MediaTypes.fromFileName("image.jpeg")) }

    @Test
    fun fromFileNameJpe() { assertEquals("image/jpeg", MediaTypes.fromFileName("image.jpe")) }

    @Test
    fun fromFileNamePng() { assertEquals("image/png", MediaTypes.fromFileName("a.png")) }

    @Test
    fun fromFileNameGif() { assertEquals("image/gif", MediaTypes.fromFileName("a.gif")) }

    @Test
    fun fromFileNameWebp() { assertEquals("image/webp", MediaTypes.fromFileName("a.webp")) }

    @Test
    fun fromFileNameBmp() { assertEquals("image/bmp", MediaTypes.fromFileName("a.bmp")) }

    @Test
    fun fromFileNameAvif() { assertEquals("image/avif", MediaTypes.fromFileName("a.avif")) }

    @Test
    fun fromFileNameHeic() { assertEquals("image/heic", MediaTypes.fromFileName("a.heic")) }

    @Test
    fun fromFileNameHeif() { assertEquals("image/heic", MediaTypes.fromFileName("a.heif")) }

    @Test
    fun fromFileNameMp4() { assertEquals("video/mp4", MediaTypes.fromFileName("a.mp4")) }

    @Test
    fun fromFileNameM4v() { assertEquals("video/mp4", MediaTypes.fromFileName("a.m4v")) }

    @Test
    fun fromFileName3gp() { assertEquals("video/3gpp", MediaTypes.fromFileName("a.3gp")) }

    @Test
    fun fromFileName3gpp() { assertEquals("video/3gpp", MediaTypes.fromFileName("a.3gpp")) }

    @Test
    fun fromFileName3g2() { assertEquals("video/3gpp", MediaTypes.fromFileName("a.3g2")) }

    @Test
    fun fromFileNameMov() { assertEquals("video/quicktime", MediaTypes.fromFileName("a.mov")) }

    @Test
    fun fromFileNameWebm() { assertEquals("video/webm", MediaTypes.fromFileName("a.webm")) }

    @Test
    fun fromFileNameMkv() { assertEquals("video/x-matroska", MediaTypes.fromFileName("a.mkv")) }

    @Test
    fun fromFileNameM4a() { assertEquals("audio/mp4", MediaTypes.fromFileName("a.m4a")) }

    @Test
    fun fromFileNameMp3() { assertEquals("audio/mpeg", MediaTypes.fromFileName("a.mp3")) }

    @Test
    fun fromFileNameAmr() { assertEquals("audio/amr", MediaTypes.fromFileName("a.amr")) }

    @Test
    fun fromFileNameOgg() { assertEquals("audio/ogg", MediaTypes.fromFileName("a.ogg")) }

    @Test
    fun fromFileNameOga() { assertEquals("audio/ogg", MediaTypes.fromFileName("a.oga")) }

    @Test
    fun fromFileNameOpus() { assertEquals("audio/ogg", MediaTypes.fromFileName("a.opus")) }

    @Test
    fun fromFileNameWav() { assertEquals("audio/x-wav", MediaTypes.fromFileName("a.wav")) }

    @Test
    fun fromFileNameAac() { assertEquals("audio/aac", MediaTypes.fromFileName("a.aac")) }

    @Test
    fun fromFileNameVcf() { assertEquals("text/x-vcard", MediaTypes.fromFileName("a.vcf")) }

    @Test
    fun fromFileNameTxt() { assertEquals("text/plain", MediaTypes.fromFileName("a.txt")) }

    @Test
    fun fromFileNamePdf() { assertEquals("application/pdf", MediaTypes.fromFileName("a.pdf")) }

    @Test
    fun fromFileNameCaseInsensitive() { assertEquals("image/jpeg", MediaTypes.fromFileName("IMAGE.JPG")) }

    @Test
    fun fromFileNameDirectorySlash() { assertEquals("image/jpeg", MediaTypes.fromFileName("dir/sub/image.jpg")) }

    @Test
    fun fromFileNameDirectoryBackslash() { assertEquals("image/jpeg", MediaTypes.fromFileName("dir\\sub\\image.jpg")) }

    @Test
    fun fromFileNameNoExtension() { assertNull(MediaTypes.fromFileName("image")) }

    @Test
    fun fromFileNameTrailingDot() { assertNull(MediaTypes.fromFileName("image.")) }

    @Test
    fun fromFileNameDotfile() { assertNull(MediaTypes.fromFileName(".hidden")) }

    @Test
    fun fromFileNameNull() { assertNull(MediaTypes.fromFileName(null)) }

    @Test
    fun fromFileNameEmpty() { assertNull(MediaTypes.fromFileName("")) }

    @Test
    fun fromFileNameUnknown() { assertNull(MediaTypes.fromFileName("a.gz")) }

    // ---- resolve ----

    @Test
    fun resolveDeclaredPassthrough() { assertEquals("image/png", MediaTypes.resolve("image/png", "a.txt")) }

    @Test
    fun resolveDeclaredNormalized() { assertEquals("image/jpeg", MediaTypes.resolve("image/JPG", "a.txt")) }

    @Test
    fun resolveDeclaredWithParameters() { assertEquals("text/plain", MediaTypes.resolve("text/plain; charset=utf-8", null)) }

    @Test
    fun resolveDeclaredGenericFallsToSniff() {
        assertEquals("image/png", MediaTypes.resolve(null, null, bytes(0x89, 0x50, 0x4E, 0x47)))
    }

    @Test
    fun resolveDeclaredGenericFallsToFileName() {
        assertEquals("image/png", MediaTypes.resolve("application/octet-stream", "a.png"))
    }

    @Test
    fun resolveDeclaredGenericFallsToOctetStream() {
        assertEquals(MediaTypes.OCTET_STREAM, MediaTypes.resolve("application/octet-stream", "a.xyz"))
    }

    @Test
    fun resolveNullHeaderSkipsSniff() { assertEquals("image/png", MediaTypes.resolve(null, "a.png", null)) }

    @Test
    fun resolveAllNull() { assertEquals(MediaTypes.OCTET_STREAM, MediaTypes.resolve(null, null)) }

    // ---- extensionFor ----

    @Test
    fun extensionForJpeg() { assertEquals("jpg", MediaTypes.extensionFor("image/jpeg")) }

    @Test
    fun extensionForJpgAlias() { assertEquals("jpg", MediaTypes.extensionFor("image/jpg")) }

    @Test
    fun extensionForPng() { assertEquals("png", MediaTypes.extensionFor("image/png")) }

    @Test
    fun extensionForGif() { assertEquals("gif", MediaTypes.extensionFor("image/gif")) }

    @Test
    fun extensionForWebp() { assertEquals("webp", MediaTypes.extensionFor("image/webp")) }

    @Test
    fun extensionForBmp() { assertEquals("bmp", MediaTypes.extensionFor("image/bmp")) }

    @Test
    fun extensionForHeic() { assertEquals("heic", MediaTypes.extensionFor("image/heic")) }

    @Test
    fun extensionForHeif() { assertEquals("heic", MediaTypes.extensionFor("image/heif")) }

    @Test
    fun extensionForAvif() { assertEquals("avif", MediaTypes.extensionFor("image/avif")) }

    @Test
    fun extensionForMp4() { assertEquals("mp4", MediaTypes.extensionFor("video/mp4")) }

    @Test
    fun extensionForVideo3gpp() { assertEquals("3gp", MediaTypes.extensionFor("video/3gpp")) }

    @Test
    fun extensionForAudio3gpp() { assertEquals("3gp", MediaTypes.extensionFor("audio/3gpp")) }

    @Test
    fun extensionForQuicktime() { assertEquals("mov", MediaTypes.extensionFor("video/quicktime")) }

    @Test
    fun extensionForWebm() { assertEquals("webm", MediaTypes.extensionFor("video/webm")) }

    @Test
    fun extensionForMkv() { assertEquals("mkv", MediaTypes.extensionFor("video/x-matroska")) }

    @Test
    fun extensionForM4a() { assertEquals("m4a", MediaTypes.extensionFor("audio/mp4")) }

    @Test
    fun extensionForMpeg() { assertEquals("mp3", MediaTypes.extensionFor("audio/mpeg")) }

    @Test
    fun extensionForAmr() { assertEquals("amr", MediaTypes.extensionFor("audio/amr")) }

    @Test
    fun extensionForOgg() { assertEquals("ogg", MediaTypes.extensionFor("audio/ogg")) }

    @Test
    fun extensionForWav() { assertEquals("wav", MediaTypes.extensionFor("audio/wav")) }

    @Test
    fun extensionForXWav() { assertEquals("wav", MediaTypes.extensionFor("audio/x-wav")) }

    @Test
    fun extensionForAac() { assertEquals("aac", MediaTypes.extensionFor("audio/aac")) }

    @Test
    fun extensionForVcard() { assertEquals("vcf", MediaTypes.extensionFor("text/vcard")) }

    @Test
    fun extensionForXVcard() { assertEquals("vcf", MediaTypes.extensionFor("text/x-vcard")) }

    @Test
    fun extensionForTxt() { assertEquals("txt", MediaTypes.extensionFor("text/plain")) }

    @Test
    fun extensionForPdf() { assertEquals("pdf", MediaTypes.extensionFor("application/pdf")) }

    @Test
    fun extensionForUnknown() { assertNull(MediaTypes.extensionFor("application/unknown")) }

    // ---- uniqueFileName ----

    @Test
    fun uniqueFileNameNull() { assertEquals("file.bin", MediaTypes.uniqueFileName(null, "application/octet-stream", emptySet())) }

    @Test
    fun uniqueFileNameNullWithMimeExtension() { assertEquals("file.png", MediaTypes.uniqueFileName(null, "image/png", emptySet())) }

    @Test
    fun uniqueFileNameBlank() { assertEquals("file.bin", MediaTypes.uniqueFileName("", "application/octet-stream", emptySet())) }

    @Test
    fun uniqueFileNameKeepsOriginalExtension() { assertEquals("image.jpg", MediaTypes.uniqueFileName("image.jpg", "image/jpeg", emptySet())) }

    @Test
    fun uniqueFileNameMimeExtensionWins() { assertEquals("image.m4a", MediaTypes.uniqueFileName("image.jpg", "audio/mp4", emptySet())) }

    @Test
    fun uniqueFileNameFallsBackToBin() { assertEquals("image.bin", MediaTypes.uniqueFileName("image", "application/x-unknown", emptySet())) }

    @Test
    fun uniqueFileNameSanitizesBase() { assertEquals("my_file_.jpg", MediaTypes.uniqueFileName("my file!.jpg", "image/jpeg", emptySet())) }

    @Test
    fun uniqueFileNameBaseExactly40Chars() {
        val name = "a".repeat(40) + ".jpg"
        assertEquals(name, MediaTypes.uniqueFileName(name, "image/jpeg", emptySet()))
    }

    @Test
    fun uniqueFileNameBaseTruncatedTo40Chars() {
        val name = "a".repeat(41) + ".jpg"
        assertEquals("a".repeat(40) + ".jpg", MediaTypes.uniqueFileName(name, "image/jpeg", emptySet()))
    }

    @Test
    fun uniqueFileNameExtensionFiveCharsAllowed() {
        assertEquals("image.abcde", MediaTypes.uniqueFileName("image.abcde", "application/x-unknown", emptySet()))
    }

    @Test
    fun uniqueFileNameExtensionSixCharsNotAllowed() {
        assertEquals("image_abcdef.bin", MediaTypes.uniqueFileName("image.abcdef", "application/x-unknown", emptySet()))
    }

    @Test
    fun uniqueFileNameDuplicateBase() { assertEquals("image_2.jpg", MediaTypes.uniqueFileName("image.jpg", "image/jpeg", setOf("image"))) }

    @Test
    fun uniqueFileNameDuplicateBaseCaseInsensitive() { assertEquals("image_2.jpg", MediaTypes.uniqueFileName("image.jpg", "image/jpeg", setOf("IMAGE"))) }

    @Test
    fun uniqueFileNameDuplicateBaseChained() {
        val used = setOf("image", "image_2")
        assertEquals("image_3.jpg", MediaTypes.uniqueFileName("image.jpg", "image/jpeg", used))
    }

    @Test
    fun uniqueFileNameUsedNamesAreBasesOnly() { assertEquals("image.jpg", MediaTypes.uniqueFileName("image.jpg", "image/jpeg", setOf("image.jpg"))) }

    @Test
    fun uniqueFileNameLastSegmentSlash() { assertEquals("photo.jpg", MediaTypes.uniqueFileName("dir/photo.jpg", "image/jpeg", emptySet())) }

    @Test
    fun uniqueFileNameLastSegmentBackslash() { assertEquals("photo.jpg", MediaTypes.uniqueFileName("dir\\photo.jpg", "image/jpeg", emptySet())) }

    @Test
    fun uniqueFileNameDotfile() { assertEquals("_hidden.bin", MediaTypes.uniqueFileName(".hidden", "application/x-unknown", emptySet())) }
}
