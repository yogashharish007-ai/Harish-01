package com.memorypuzzle.autosolver.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.memorypuzzle.autosolver.R
import com.memorypuzzle.autosolver.databinding.ItemLogEntryBinding
import com.memorypuzzle.autosolver.model.LogCategory
import com.memorypuzzle.autosolver.model.LogEntry

class LogAdapter : RecyclerView.Adapter<LogAdapter.LogViewHolder>() {

    private var entries: List<LogEntry> = emptyList()

    fun submitList(updated: List<LogEntry>) {
        entries = updated
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): LogViewHolder {
        val binding = ItemLogEntryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return LogViewHolder(binding)
    }

    override fun onBindViewHolder(holder: LogViewHolder, position: Int) {
        val item = entries[position]
        val ctx = holder.itemView.context
        holder.binding.tvLogTime.text = item.timestamp
        holder.binding.tvLogTag.text = item.category.name
        holder.binding.tvLogMessage.text = item.message

        val colorRes = when (item.category) {
            LogCategory.MATCH -> R.color.accent_emerald
            LogCategory.VISION -> R.color.accent_sky
            LogCategory.MEMORY -> R.color.accent_amber
            LogCategory.TAP -> R.color.text_primary
            LogCategory.SYSTEM -> R.color.text_secondary
        }
        holder.binding.tvLogTag.setTextColor(ContextCompat.getColor(ctx, colorRes))
    }

    override fun getItemCount(): Int = entries.size

    class LogViewHolder(val binding: ItemLogEntryBinding) : RecyclerView.ViewHolder(binding.root)
}
