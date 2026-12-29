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
package dev.octoshrimpy.quik.repository

import android.content.Context
import android.content.res.AssetManager
import com.squareup.moshi.Moshi
import dev.octoshrimpy.quik.model.EmojiReaction
import dev.octoshrimpy.quik.model.Message
import io.realm.Realm
import io.realm.RealmQuery
import org.junit.Assert.assertEquals
import org.junit.Test
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.`when`
import org.mockito.Mockito.mock

/** DEF-2: reaction ids come from the stored reactions, not from the message ids. */
class EmojiReactionIdTest {
    private val context = mock(Context::class.java).also {
        `when`(it.assets).thenReturn(mock(AssetManager::class.java))
    }
    private val repo = EmojiReactionRepositoryImpl(context, Moshi.Builder().build())

    @Suppress("UNCHECKED_CAST")
    private fun idOfNewReaction(maxStored: Long?): Long {
        val query = mock(RealmQuery::class.java) as RealmQuery<EmojiReaction>
        `when`(query.max("id")).thenReturn(maxStored)
        val realm = mock(Realm::class.java)
        `when`(realm.where(EmojiReaction::class.java)).thenReturn(query)
        `when`(realm.copyToRealm(any(EmojiReaction::class.java))).thenAnswer { it.arguments[0] }

        val target = Message().apply { id = 1 }
        repo.applyOwnPending(Message().apply { id = 2 }, ParsedEmojiReaction("x", "hi"), target, realm)
        return target.emojiReactions.single().id
    }

    @Test fun followsTheHighestStoredReactionIdEvenAboveTheMessageIds() {
        assertEquals(901L, idOfNewReaction(900L))
    }

    @Test fun startsAtOneWithNoReactions() {
        assertEquals(1L, idOfNewReaction(null))
    }
}
