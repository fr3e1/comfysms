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

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Source guards for fixes whose code needs Android and Realm to run (review M13-code-C, QA m12). */
class ChatScreenGuardTest {

    private fun source(path: String) = File("src/main/java/com/moez/QKSMS/$path").readText()

    private val viewModel = source("feature/compose/ComposeViewModel.kt")
    private val adapter = source("feature/compose/MessagesAdapter.kt")

    @Test fun undoIsNeverDroppedAndStopsTheSendFirst() {
        val intent = viewModel.substringAfter("view.cancelDelayedIntent").substringBefore(".subscribe(")
        assertFalse("send." in intent)
        val cancel = viewModel.substringAfter("private fun cancelDelayed(")
        assertTrue(cancel.indexOf("cancelDelayedSmsAlarm") < cancel.indexOf("Single.fromCallable"))
    }

    @Test fun quickReplyResultGoesToTheCurrentView() {
        val reply = source("feature/qkreply/QkReplyViewModel.kt")
        assertTrue("sentDrafts.onNext(rest)" in reply)
        assertTrue("{ onSent(body) }" in reply)
    }

    @Test fun aFailureNobodySeesIsKeptAsDraftAndNotified() {
        val problem = viewModel.substringAfter("private fun onSendProblem(").substringBefore("private fun onScreen")
        assertTrue("if (onScreen()) return" in problem)
        assertTrue("saveDraft(" in problem && "notifyReplyFailed(" in problem)
    }

    @Test fun sendWaitsForKeyboardContent() {
        assertTrue("if (send.locked || keyboardCopies > 0) return" in viewModel)
        assertTrue("state.copyingKeyboard" in source("feature/compose/ComposeActivity.kt"))
        val keyboard = source("common/widget/QkEditText.kt").substringAfter("OnCommitContentListener {")
        assertTrue("swallowing it\n            false" in keyboard)
    }

    @Test fun reactionChipTogglesWhileSelecting() {
        assertTrue("if (!toggleIfSelecting(holder)) reactionClicks.onNext" in adapter)
    }

    @Test fun sharedTextIsAppliedOnceAndAResyncDoesNotEraseTyping() {
        assertTrue("pendingSharedText = \"\"  // once" in viewModel)
        assertTrue("draft.isNotBlank() || composerText.isBlank()" in viewModel)
    }

    @Test fun theOpenConversationSurvivesAResync() {
        assertFalse("getConversationAsync" in viewModel)
        assertTrue("copyFromRealm(row)" in viewModel)
        assertTrue("subscribe(conversation::onNext, ::streamFailed)" in viewModel)
    }

    @Test fun linksTakeTheBubbleTextColour() {
        val calls = Regex("setLinkTextColor\\((.*)\\)").findAll(adapter).map { it.groupValues[1] }.toList()
        assertEquals(listOf("textColors", "textColors"), calls)
    }

}
