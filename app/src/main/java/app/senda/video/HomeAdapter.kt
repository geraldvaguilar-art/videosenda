/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.ImageView
import androidx.core.view.isVisible
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import coil3.load
import coil3.request.error
import coil3.request.placeholder
import java.time.Instant
import java.time.ZoneOffset
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.ItemHomeVideoBinding
import org.schabi.newpipe.util.Localization
import org.schabi.newpipe.util.image.CoilHelper
import org.schabi.newpipe.util.image.ImageStrategy

class HomeAdapter(private val listener: Listener) : ListAdapter<Video, HomeAdapter.Holder>(Difference) {

    interface Listener {
        fun onOpen(video: Video)
        fun onMenu(video: Video)
        fun onChannel(video: Video)
        fun onSeen(video: Video)
    }

    class Holder(val binding: ItemHomeVideoBinding) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemHomeVideoBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        val holder = Holder(binding)
        fun withVideo(action: (Video) -> Unit) {
            currentList.getOrNull(holder.bindingAdapterPosition)?.let(action)
        }
        binding.root.setOnClickListener { withVideo(listener::onOpen) }
        binding.root.setOnLongClickListener {
            withVideo(listener::onMenu)
            true
        }
        binding.menu.setOnClickListener { withVideo(listener::onMenu) }
        binding.avatar.setOnClickListener { withVideo(listener::onChannel) }
        return holder
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val video = getItem(position)
        val context = holder.itemView.context
        with(holder.binding) {
            title.text = video.title
            duration.text = Localization.getDurationString(video.duration)
            details.text = Localization.concatenateStrings(
                video.channelName,
                if (video.views >= 0) Localization.shortViewCount(context, video.views) else "",
                video.uploadTime
                    ?.let { Localization.relativeTime(Instant.ofEpochMilli(it).atOffset(ZoneOffset.UTC)) }
                    ?: video.uploadText.orEmpty()
            )
            loadThumbnail(thumbnail, video)
            avatar.isVisible = ImageStrategy.shouldLoadImages()
            CoilHelper.loadAvatar(avatar, video.avatar)
        }
    }

    override fun onViewAttachedToWindow(holder: Holder) {
        currentList.getOrNull(holder.bindingAdapterPosition)?.let(listener::onSeen)
    }

    companion object {
        /**
         * The pictures in YouTube's lists are small for the whole width of the screen, so the big one
         * is used, unless low quality was chosen in the settings. Some old videos do not have it.
         */
        fun loadThumbnail(view: ImageView, video: Video) {
            val context = view.context
            val quality = PreferenceManager.getDefaultSharedPreferences(context)
                .getString(context.getString(R.string.image_quality_key), null)
            val low = quality == context.getString(R.string.image_quality_low_key)
            if (!ImageStrategy.shouldLoadImages() || low) {
                CoilHelper.loadThumbnail(view, video.thumbnail)
                return
            }
            view.load("https://i.ytimg.com/vi/${video.id}/hq720.jpg") {
                placeholder(R.drawable.placeholder_thumbnail_video)
                error(R.drawable.placeholder_thumbnail_video)
                listener(onError = { _, _ -> CoilHelper.loadThumbnail(view, video.thumbnail) })
            }
        }
    }

    private object Difference : DiffUtil.ItemCallback<Video>() {
        override fun areItemsTheSame(oldItem: Video, newItem: Video) = oldItem.id == newItem.id
        override fun areContentsTheSame(oldItem: Video, newItem: Video) = oldItem == newItem
    }
}
