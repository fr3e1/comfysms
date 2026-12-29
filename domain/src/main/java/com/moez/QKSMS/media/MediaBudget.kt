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

object MediaBudget {
    enum class Kind(val weight: Int) { FIXED(0), IMAGE(1), GIF(2), VIDEO(4) }

    data class Item(val kind: Kind, val sourceBytes: Long, val minBytes: Long)

    sealed class Result {
        data class Ok(val bytes: List<Long>) : Result()
        data class TooLarge(val requiredBytes: Long) : Result()
    }

    /**
     * Splits usableBytes among items by need, then distributes the remainder by weight.
     */
    fun split(usableBytes: Long, items: List<Item>): Result {
        if (items.isEmpty()) return Result.Ok(emptyList())

        val needs = items.map { if (it.kind == Kind.FIXED) it.sourceBytes else it.minBytes }
        // Saturate: a wrapped (negative) sum would accept attachments that cannot fit.
        val totalNeed = needs.fold(0L) { sum, need -> if (need > Long.MAX_VALUE - sum) Long.MAX_VALUE else sum + need }
        if (totalNeed > usableBytes) return Result.TooLarge(totalNeed)

        val caps = items.mapIndexed { index, item ->
            if (item.kind == Kind.FIXED) needs[index] else Math.max(item.sourceBytes, item.minBytes)
        }
        val given = needs.toMutableList()
        var remaining = usableBytes - totalNeed
        var open = items.indices.filter { given[it] < caps[it] }

        while (open.isNotEmpty() && remaining > 0) {
            val totalWeight = open.sumOf { items[it].kind.weight }
            if (totalWeight == 0) break
            // floor(remaining * weight / totalWeight) without overflowing the multiplication.
            val shares = open.map { idx ->
                val weight = items[idx].kind.weight
                remaining / totalWeight * weight + remaining % totalWeight * weight / totalWeight
            }
            val raisable = open.mapIndexed { i, idx -> idx to shares[i] }.filter { (idx, share) ->
                caps[idx] - given[idx] <= share
            }.map { it.first }
            if (raisable.isNotEmpty()) {
                for (idx in raisable) {
                    remaining -= caps[idx] - given[idx]
                    given[idx] = caps[idx]
                }
                open = open.filter { given[it] < caps[it] }
            } else {
                for ((i, idx) in open.withIndex()) {
                    given[idx] += shares[i]
                    remaining -= shares[i]
                }
                break
            }
        }

        return Result.Ok(given)
    }
}
