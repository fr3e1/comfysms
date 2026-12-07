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
package dev.octoshrimpy.quik.feature.compose.reaction

import android.app.Activity
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import dev.octoshrimpy.quik.R
import dev.octoshrimpy.quik.reaction.ReactionEmojis
import dev.octoshrimpy.quik.reaction.ReactionText

/** The full emoji grid behind the bar's "more" button. */
class ReactionPickerDialog(private val activity: Activity) {

    private var dialog: AlertDialog? = null

    fun show(ownEmoji: String?, onPick: (String) -> Unit) {
        dismiss()

        val list = RecyclerView(activity).apply {
            layoutManager = GridLayoutManager(activity, SPAN_COUNT)
        }
        val shown = MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.comfy_reaction_picker_title)
            .setView(list)
            .setNegativeButton(android.R.string.cancel, null)
            .create()
        list.adapter = EmojiAdapter(ReactionEmojis.MORE, ownEmoji) { emoji ->
            shown.dismiss()
            onPick(emoji)
        }
        shown.setOnDismissListener { if (dialog === shown) dialog = null }
        dialog = shown
        shown.show()
    }

    fun dismiss() {
        dialog?.dismiss()
        dialog = null
    }

    private class EmojiAdapter(
        private val emojis: List<String>,
        private val ownEmoji: String?,
        private val onPick: (String) -> Unit
    ) : RecyclerView.Adapter<EmojiAdapter.Holder>() {

        class Holder(val view: TextView) : RecyclerView.ViewHolder(view)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
            Holder(LayoutInflater.from(parent.context).inflate(R.layout.reaction_picker_item, parent, false) as TextView)

        override fun getItemCount(): Int = emojis.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val emoji = emojis[position]
            val own = ownEmoji != null && ReactionText.sameEmoji(emoji, ownEmoji)
            holder.view.text = emoji
            holder.view.contentDescription = holder.view.context.getString(
                if (own) R.string.comfy_reaction_remove else R.string.comfy_reaction_react_with, emoji
            )
            if (own) holder.view.setBackgroundResource(R.drawable.reaction_selected_bg)
            else holder.view.background = null
            holder.view.setOnClickListener { onPick(emoji) }
        }

    }

    private companion object {
        const val SPAN_COUNT = 7
    }

}
