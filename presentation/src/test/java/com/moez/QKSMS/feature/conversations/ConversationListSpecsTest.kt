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
package dev.octoshrimpy.quik.feature.conversations

import dev.octoshrimpy.quik.util.Preferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConversationListSpecsTest {

    @Test
    fun iconMappingCoversEveryAction() {
        assertNull(SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_NONE))
        assertEquals(SwipeIcon.ARCHIVE, SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_ARCHIVE))
        assertEquals(SwipeIcon.DELETE, SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_DELETE))
        assertEquals(SwipeIcon.BLOCK, SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_BLOCK))
        assertEquals(SwipeIcon.CALL, SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_CALL))
        assertEquals(SwipeIcon.READ, SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_READ))
        assertEquals(SwipeIcon.UNREAD, SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_UNREAD))
        assertEquals(SwipeIcon.SPEAK, SwipeVisuals.iconFor(Preferences.SWIPE_ACTION_SPEAK))
        assertNull(SwipeVisuals.iconFor(99))
    }

    @Test
    fun swipeDirsFollowActions() {
        val right = 8
        val left = 4
        val none = Preferences.SWIPE_ACTION_NONE
        val archive = Preferences.SWIPE_ACTION_ARCHIVE
        assertEquals(0, SwipeVisuals.swipeDirs(none, none, right, left))
        assertEquals(right, SwipeVisuals.swipeDirs(archive, none, right, left))
        assertEquals(left, SwipeVisuals.swipeDirs(none, archive, right, left))
        assertEquals(right or left, SwipeVisuals.swipeDirs(archive, archive, right, left))
    }

    @Test
    fun progressIsClampedAndSymmetric() {
        assertEquals(0f, SwipeVisuals.progress(0f, 1000), 0f)
        assertEquals(0.5f, SwipeVisuals.progress(250f, 1000), 0.0001f)
        assertEquals(0.5f, SwipeVisuals.progress(-250f, 1000), 0.0001f)
        assertEquals(1f, SwipeVisuals.progress(500f, 1000), 0f)
        assertEquals(1f, SwipeVisuals.progress(900f, 1000), 0f)
        assertEquals(0f, SwipeVisuals.progress(100f, 0), 0f)
    }

    @Test
    fun iconAlphaRamp() {
        assertEquals(0, SwipeVisuals.iconAlpha(0f))
        assertEquals(0, SwipeVisuals.iconAlpha(0.2f))
        assertEquals(128, SwipeVisuals.iconAlpha(0.4f))
        assertEquals(255, SwipeVisuals.iconAlpha(0.6f))
        assertEquals(255, SwipeVisuals.iconAlpha(1f))
    }

    @Test
    fun blendInterpolatesEveryChannel() {
        val a = 0xFF000000.toInt()
        val b = 0xFFFFFFFF.toInt()
        assertEquals(a, SwipeVisuals.blend(a, b, 0f))
        assertEquals(b, SwipeVisuals.blend(a, b, 1f))
        assertEquals(0xFF808080.toInt(), SwipeVisuals.blend(a, b, 0.5f))
        assertEquals(b, SwipeVisuals.blend(a, b, 7f))
        assertEquals(a, SwipeVisuals.blend(a, b, -1f))
        assertEquals(0x80FF0000.toInt(), SwipeVisuals.blend(0x80FF0000.toInt(), 0x80FF0000.toInt(), 0.3f))
    }

    @Test
    fun avatarDisplayOptions() {
        assertTrue(ListDisplay.showAvatar(true))
        assertFalse(ListDisplay.showAvatar(false))
        assertNull(ListDisplay.avatarCornerDp(Preferences.AVATAR_SHAPE_CIRCLE))
        assertEquals(12f, ListDisplay.avatarCornerDp(Preferences.AVATAR_SHAPE_ROUNDED_SQUARE)!!, 0f)
        assertNull(ListDisplay.avatarCornerDp(42))
    }

    @Test
    fun appearWindowOpensOnlyForLoadedNonEmptyData() {
        val t = ListAppearTracker()
        assertFalse(t.onDataDelivered(loaded = false, size = 3))
        assertFalse(t.onDataDelivered(loaded = true, size = 0))
        assertFalse(t.shouldAnimate(1))
        assertTrue(t.onDataDelivered(loaded = true, size = 3))
        assertFalse("already open", t.onDataDelivered(loaded = true, size = 3))
    }

    @Test
    fun eachIdAnimatesOnceAndOnlyInTheFirstLoad() {
        val t = ListAppearTracker()
        t.onDataDelivered(true, 2)
        assertTrue(t.shouldAnimate(1))
        assertFalse("rebind", t.shouldAnimate(1))
        assertTrue(t.shouldAnimate(2))
        t.onFirstDraw()
        assertFalse(t.isOpen)
        assertFalse("window closed", t.shouldAnimate(3))
        assertFalse("later data sets never reopen it", t.onDataDelivered(true, 5))
        assertFalse(t.shouldAnimate(4))
    }

    @Test
    fun firstDrawWithoutWindowIsIgnored() {
        val t = ListAppearTracker()
        t.onFirstDraw()
        assertTrue("an early draw must not consume the first real load", t.onDataDelivered(true, 1))
    }

    @Test
    fun keepValidDropsDeletedRowsWithoutReadingThem() {
        val rows = listOf("alive", "deleted", "alive2")
        val read = mutableListOf<String>()
        val kept = ListDisplay.keepValid(rows) { it != "deleted" }.onEach { read += it }
        assertEquals(listOf("alive", "alive2"), kept)
        assertEquals(kept, read)
        assertTrue(ListDisplay.keepValid(emptyList<String>()) { true }.isEmpty())
        assertTrue(ListDisplay.keepValid(rows) { false }.isEmpty())
    }

    @Test
    fun changedIdsIsTheSymmetricDifference() {
        assertEquals(emptySet<Long>(), ListDisplay.changedIds(emptySet(), emptySet()))
        assertEquals(setOf(11L), ListDisplay.changedIds(emptySet(), setOf(11L)))
        assertEquals(setOf(11L), ListDisplay.changedIds(setOf(11L), emptySet()))
        assertEquals(setOf(1L, 3L), ListDisplay.changedIds(setOf(1L, 2L), setOf(2L, 3L)))
        assertEquals(emptySet<Long>(), ListDisplay.changedIds(setOf(5L), setOf(5L)))
    }
}
