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
package dev.octoshrimpy.quik.feature.compose

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The shared text files must live where the FileProvider cache-path exposes them (security narrowed it). */
class SharedTextCachePathTest {

    @Test fun shareDirMatchesFileProviderPath() {
        val vm = File("src/main/java/com/moez/QKSMS/feature/compose/ComposeViewModel.kt").readText()
        val dir = Regex("""SHARED_TEXT_CACHE_DIR\s*=\s*"([^"]+)"""").find(vm)!!.groupValues[1]
        assertTrue(vm.contains("\"\$SHARED_TEXT_CACHE_DIR/"))

        val xml = File("../domain/src/main/res/xml/messages_text_file_provider_paths.xml").readText()
        val path = Regex("""<cache-path[^>]*path="([^"]*)"""").find(xml)!!.groupValues[1]
        assertEquals("$dir/", path)
    }

}
