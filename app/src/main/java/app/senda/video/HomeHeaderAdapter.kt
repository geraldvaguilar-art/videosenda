/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import org.schabi.newpipe.databinding.ItemHomeHeaderBinding
import org.schabi.newpipe.databinding.ItemUnfinishedBinding

/** What goes above the videos: the filters and those left halfway. */
class HomeHeaderAdapter(
    private val onFilter: (Filter) -> Unit,
    onOpen: (Video) -> Unit,
    onMenu: (Video) -> Unit
) : RecyclerView.Adapter<HomeHeaderAdapter.Holder>() {

    class Holder(val binding: ItemHomeHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    private val unfinishedAdapter = UnfinishedAdapter(onOpen, onMenu)
    private var filter = Filter.ALL
    private var showFilters = false
    private var showUnfinished = false

    fun update(unfinished: List<Unfinished>, filter: Filter, showFilters: Boolean) {
        unfinishedAdapter.submitList(unfinished)
        // With a filter chosen, only what was asked for
        val showUnfinished = unfinished.isNotEmpty() && filter == Filter.ALL
        if (filter == this.filter && showFilters == this.showFilters && showUnfinished == this.showUnfinished) return
        this.filter = filter
        this.showFilters = showFilters
        this.showUnfinished = showUnfinished
        notifyItemChanged(0, Unit)
    }

    override fun getItemCount() = 1

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemHomeHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        binding.unfinished.adapter = unfinishedAdapter
        buttons(binding).forEach { (filter, button) -> button.setOnClickListener { onFilter(filter) } }
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) = with(holder.binding) {
        filters.isVisible = showFilters
        buttons(this).forEach { (key, button) -> button.isSelected = key == filter }
        unfinishedTitle.isVisible = showUnfinished
        unfinished.isVisible = showUnfinished
    }

    private fun buttons(binding: ItemHomeHeaderBinding): Map<Filter, TextView> = mapOf(
        Filter.ALL to binding.filterAll,
        Filter.NEW to binding.filterNew,
        Filter.SHORT to binding.filterShort,
        Filter.LONG to binding.filterLong
    )
}

private class UnfinishedAdapter(
    private val onOpen: (Video) -> Unit,
    private val onMenu: (Video) -> Unit
) : ListAdapter<Unfinished, UnfinishedAdapter.Holder>(Difference) {

    class Holder(val binding: ItemUnfinishedBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        ItemUnfinishedBinding.inflate(LayoutInflater.from(parent.context), parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val item = getItem(position)
        with(holder.binding) {
            name.text = item.video.title
            channel.text = item.video.channelName
            progress.progress = item.percent
            HomeAdapter.loadThumbnail(thumbnail, item.video)
            root.setOnClickListener { onOpen(item.video) }
            root.setOnLongClickListener {
                onMenu(item.video)
                true
            }
        }
    }

    private object Difference : DiffUtil.ItemCallback<Unfinished>() {
        override fun areItemsTheSame(oldItem: Unfinished, newItem: Unfinished) = oldItem.video.id == newItem.video.id
        override fun areContentsTheSame(oldItem: Unfinished, newItem: Unfinished) = oldItem == newItem
    }
}
