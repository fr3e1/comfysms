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
package dev.octoshrimpy.quik.feature.chatbackgroundeditor

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Guards the rotation crash: Glide.with(view/activity) throws once the activity is destroyed (onDestroyView). */
class ChatBackgroundEditorGlideGuardTest {

    private fun controllerSource(): String {
        val relative = "src/main/java/com/moez/QKSMS/feature/chatbackgroundeditor/ChatBackgroundEditorController.kt"
        val file = listOf(File(relative), File("presentation/$relative")).first { it.isFile }
        return file.readText()
    }

    @Test fun glideIsOnlyUsedThroughTheApplicationContext() {
        val uses = controllerSource().lines().filter { it.contains("Glide.with(") && !it.trimStart().startsWith("*") }
        assertEquals(1, uses.size)
        assertTrue(uses.single().contains("applicationContext"))
    }
}
