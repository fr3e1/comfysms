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

import org.junit.Test
import org.junit.Assert.assertEquals

class MediaBudgetTest {

    @Test
    fun splitEmpty() {
        assertEquals(MediaBudget.Result.Ok(emptyList()), MediaBudget.split(1000, emptyList()))
    }

    @Test
    fun splitTooLarge() {
        val items = listOf(MediaBudget.Item(MediaBudget.Kind.FIXED, 1000, 100))
        assertEquals(MediaBudget.Result.TooLarge(1000), MediaBudget.split(500, items))
    }

    @Test
    fun splitNeedEqualsUsableIsOk() {
        val items = listOf(MediaBudget.Item(MediaBudget.Kind.FIXED, 500, 100))
        assertEquals(MediaBudget.Result.Ok(listOf(500L)), MediaBudget.split(500, items))
    }

    @Test
    fun splitNeedOneMoreThanUsableIsTooLarge() {
        val items = listOf(MediaBudget.Item(MediaBudget.Kind.FIXED, 501, 100))
        assertEquals(MediaBudget.Result.TooLarge(501), MediaBudget.split(500, items))
    }

    @Test
    fun splitAllFixed() {
        val items = listOf(
            MediaBudget.Item(MediaBudget.Kind.FIXED, 100, 50),
            MediaBudget.Item(MediaBudget.Kind.FIXED, 200, 50)
        )
        assertEquals(MediaBudget.Result.Ok(listOf(100L, 200L)), MediaBudget.split(500, items))
    }

    @Test
    fun splitFixedIgnoresMinBytes() {
        val items = listOf(MediaBudget.Item(MediaBudget.Kind.FIXED, 50, 100))
        assertEquals(MediaBudget.Result.Ok(listOf(50L)), MediaBudget.split(500, items))
    }

    @Test
    fun splitSingleFlexibleCapped() {
        val items = listOf(MediaBudget.Item(MediaBudget.Kind.IMAGE, 100, 50))
        assertEquals(MediaBudget.Result.Ok(listOf(100L)), MediaBudget.split(1000, items))
    }

    @Test
    fun splitSingleFlexibleMinIsCap() {
        val items = listOf(MediaBudget.Item(MediaBudget.Kind.IMAGE, 50, 100))
        assertEquals(MediaBudget.Result.Ok(listOf(100L)), MediaBudget.split(1000, items))
    }

    @Test
    fun splitEqualWeightsShareEvenly() {
        val items = listOf(
            MediaBudget.Item(MediaBudget.Kind.IMAGE, 1000, 10),
            MediaBudget.Item(MediaBudget.Kind.IMAGE, 1000, 10)
        )
        assertEquals(MediaBudget.Result.Ok(listOf(500L, 500L)), MediaBudget.split(1000, items))
    }

    @Test
    fun splitDifferentWeightsShareProportionally() {
        val items = listOf(
            MediaBudget.Item(MediaBudget.Kind.IMAGE, 1000, 10),
            MediaBudget.Item(MediaBudget.Kind.GIF, 1000, 10)
        )
        assertEquals(MediaBudget.Result.Ok(listOf(336L, 663L)), MediaBudget.split(1000, items))
    }

    @Test
    fun splitOneItemCapsThenRemainingShares() {
        val items = listOf(
            MediaBudget.Item(MediaBudget.Kind.IMAGE, 100, 10),
            MediaBudget.Item(MediaBudget.Kind.VIDEO, 10000, 10)
        )
        assertEquals(MediaBudget.Result.Ok(listOf(100L, 900L)), MediaBudget.split(1000, items))
    }

    @Test
    fun splitChainOfCaps() {
        val items = listOf(
            MediaBudget.Item(MediaBudget.Kind.IMAGE, 100, 10),
            MediaBudget.Item(MediaBudget.Kind.GIF, 1000, 10),
            MediaBudget.Item(MediaBudget.Kind.VIDEO, 1000, 10)
        )
        assertEquals(MediaBudget.Result.Ok(listOf(100L, 303L, 596L)), MediaBudget.split(1000, items))
    }
}
