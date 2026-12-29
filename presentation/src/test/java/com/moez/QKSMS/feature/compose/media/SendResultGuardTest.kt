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
package dev.octoshrimpy.quik.feature.compose.media

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Sending and saving must report what happened (CONTRACT 15.12): `execute` swallows errors. */
class SendResultGuardTest {

    private val feature = "src/main/java/com/moez/QKSMS/feature"

    @Test fun composerAndPopupReplyWaitForTheResult() {
        listOf("compose/ComposeViewModel.kt", "qkreply/QkReplyViewModel.kt").forEach { path ->
            val source = File("$feature/$path").readText()
            assertTrue(path, "sendNewMessage.executeWithResult(" in source)
            assertFalse(path, Regex("(sendNewMessage|addScheduledMessage|saveImage)\\.execute\\(")
                .containsMatchIn(source))
        }
    }

    @Test fun schedulingAndSavingWaitForTheResultToo() {
        val source = File("$feature/compose/ComposeViewModel.kt").readText()
        assertTrue("addScheduledMessage.executeWithResult(" in source)
        assertTrue("saveImage.executeWithResult(" in source)
    }

}
