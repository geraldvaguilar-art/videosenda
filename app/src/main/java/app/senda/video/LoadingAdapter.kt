/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.schabi.newpipe.R

/** Grey shapes in the place of the videos while the first ones arrive. */
class LoadingAdapter : RecyclerView.Adapter<LoadingAdapter.Holder>() {

    class Holder(view: View) : RecyclerView.ViewHolder(view)

    private var loading = false

    fun setLoading(loading: Boolean) {
        if (loading == this.loading) return
        this.loading = loading
        if (loading) notifyItemRangeInserted(0, COUNT) else notifyItemRangeRemoved(0, COUNT)
    }

    override fun getItemCount() = if (loading) COUNT else 0

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = Holder(
        LayoutInflater.from(parent.context).inflate(R.layout.item_home_loading, parent, false)
    )

    override fun onBindViewHolder(holder: Holder, position: Int) = Unit

    private companion object {
        const val COUNT = 4
    }
}
