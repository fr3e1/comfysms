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
package dev.octoshrimpy.quik.feature.chatbackground

/** Pure naming and sweep rules for the files under filesDir/chat_background. Names come only from numeric ids. */
object ChatBackgroundFiles {

    const val DIR = "chat_background"
    const val GLOBAL_NAME = "global.jpg"
    const val TEMP_MAX_AGE_MS = 60 * 60 * 1000L

    private val THREAD_FILE = Regex("^thread_([0-9]{1,19})\\.jpg$")

    /** 0 -> "global.jpg"; > 0 -> "thread_<id>.jpg"; < 0 -> IllegalArgumentException. */
    fun fileName(threadId: Long): String = when {
        threadId == 0L -> GLOBAL_NAME
        threadId > 0 -> "thread_$threadId.jpg"
        else -> throw IllegalArgumentException("negative thread id")
    }

    /** ^thread_([0-9]{1,19})\.jpg$ and > 0, else null. */
    fun threadIdOf(fileName: String): Long? {
        val match = THREAD_FILE.matchEntire(fileName) ?: return null
        val id = match.groupValues[1].toLongOrNull() ?: return null
        return if (id > 0) id else null
    }

    /**
     * Sweep guard (ADR-041): providerThreadIds == null (query failed) or realmThreadIds empty -> empty list. Else the
     * names with threadIdOf != null whose id is in NEITHER realmThreadIds NOR providerThreadIds.
     */
    fun orphans(fileNames: List<String>, realmThreadIds: Set<Long>, providerThreadIds: Set<Long>?): List<String> {
        if (providerThreadIds == null || realmThreadIds.isEmpty()) return emptyList()
        return fileNames.filter { name ->
            val id = threadIdOf(name)
            id != null && id !in realmThreadIds && id !in providerThreadIds
        }
    }

    /** Import copy of the picked photo, created in cacheDir/IMPORT_DIR (L3). */
    const val IMPORT_DIR = "chat_background_import"
    const val IMPORT_TEMP_PREFIX = "chat_bg_"

    /**
     * Our temp files (".jpg.tmp" output, or "chat_bg_*.tmp" import copies) whose lastModified is older than
     * nowMillis - TEMP_MAX_AGE_MS.
     */
    fun staleTemps(files: List<Pair<String, Long>>, nowMillis: Long): List<String> =
        files.filter { (name, modified) -> isOurTemp(name) && modified < nowMillis - TEMP_MAX_AGE_MS }
            .map { it.first }

    private fun isOurTemp(name: String) =
        name.endsWith(".jpg.tmp") || (name.startsWith(IMPORT_TEMP_PREFIX) && name.endsWith(".tmp"))

    /**
     * Sweep race guard (I1): names whose lastModified is before the moment the sweep took its id snapshots. A file
     * written after that (a chat created during the sweep) is not judged against the older snapshots.
     */
    fun settled(files: List<Pair<String, Long>>, sweepStartMillis: Long): List<String> =
        files.filter { it.second < sweepStartMillis }.map { it.first }
}

/** Exact preference keys of one background scope; never prefix matches (chatBackground_1 vs chatBackground_12). */
object ChatBackgroundKeys {

    private val BASE_NAMES = listOf(
        "chatBackground", "chatBackgroundColor", "chatBackgroundImageVersion", "chatBackgroundDim",
        "chatBackgroundBlur", "chatBackgroundFocusX", "chatBackgroundFocusY", "chatBackgroundZoom",
        "chatBackgroundLuma", "chatBackgroundSeed", "chatBackgroundAutoDim", "chatBackgroundMatchColors"
    )

    /** Per-thread only: the recipients fingerprint (L1). */
    private const val FINGERPRINT = "chatBackgroundFingerprint"

    /** The 12 global keys. */
    fun globalKeys(): List<String> = BASE_NAMES

    /** The 13 per-thread keys (12 settings + the fingerprint) for threadId > 0; empty otherwise. */
    fun perThreadKeys(threadId: Long): List<String> =
        if (threadId > 0) (BASE_NAMES + FINGERPRINT).map { "${it}_$threadId" } else emptyList()

    /** true iff key is in globalKeys() or perThreadKeys(threadId) (threadId <= 0: global only). */
    fun isRelevant(key: String, threadId: Long): Boolean =
        key in BASE_NAMES || (threadId > 0 && key in perThreadKeys(threadId))
}
