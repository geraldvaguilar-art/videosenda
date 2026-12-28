/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import androidx.preference.PreferenceManager
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.schabi.newpipe.BaseFragment
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.FragmentSuggestionsBinding
import org.schabi.newpipe.databinding.SuggestionsHeaderBinding
import org.schabi.newpipe.extractor.stream.StreamInfo
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.fragments.list.videos.RelatedItemsFragment
import org.schabi.newpipe.info_list.dialog.InfoItemDialog
import org.schabi.newpipe.util.NavigationHelper

/** The suggested videos under a video, as big as those on the home screen. */
class SuggestionsFragment :
    BaseFragment(),
    HomeAdapter.Listener {

    private var binding: FragmentSuggestionsBinding? = null

    private val showTimer: () -> Unit = {
        (binding?.videos?.adapter as? ConcatAdapter)?.adapters?.first()?.notifyItemChanged(0)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = FragmentSuggestionsBinding.inflate(inflater, container, false).also { binding = it }.root

    override fun onViewCreated(rootView: View, savedInstanceState: Bundle?) {
        super.onViewCreated(rootView, savedInstanceState)
        val binding = binding ?: return
        val videos = videos()
        val header = HeaderAdapter(arguments?.getBoolean(HAS_DUB) == true)
        val adapter = HomeAdapter(this)
        val columns = HomeFragment.columns(resources)
        binding.videos.layoutManager = GridLayoutManager(requireContext(), columns).apply {
            spanSizeLookup = object : GridLayoutManager.SpanSizeLookup() {
                override fun getSpanSize(position: Int) = if (position < header.itemCount) columns else 1
            }
        }
        binding.videos.adapter = ConcatAdapter(header, adapter)
        adapter.submitList(videos)
        binding.empty.isVisible = videos.isEmpty()
    }

    @Suppress("UNCHECKED_CAST")
    private fun videos(): List<Video> {
        val items = arguments?.let { BundleCompat.getSerializable(it, ITEMS, ArrayList::class.java) }
            as ArrayList<StreamInfoItem>?
        return items.orEmpty().mapNotNull(Video::from).distinctBy { it.id }
    }

    override fun onResume() {
        super.onResume()
        SleepTimer.onChange = showTimer
        showTimer()
    }

    override fun onPause() {
        if (SleepTimer.onChange === showTimer) SleepTimer.onChange = null
        super.onPause()
    }

    override fun onDestroyView() {
        binding?.videos?.adapter = null
        binding = null
        super.onDestroyView()
    }

    override fun onOpen(video: Video) {
        NavigationHelper.openVideoDetailFragment(requireContext(), fm, YOUTUBE_ID, video.url, video.title, null, false)
    }

    override fun onChannel(video: Video) {
        val url = video.channelUrl ?: return
        NavigationHelper.openChannelFragment(this, video.toStreamInfoItem(), url)
    }

    /** It belongs to the parent, because this fragment is replaced when another video starts. */
    override fun onMenu(video: Video) {
        val owner = parentFragment ?: this
        InfoItemDialog.Builder(requireActivity(), requireContext(), owner, video.toStreamInfoItem()).create().show()
    }

    override fun onSeen(video: Video) = Unit

    /** The switches to hear the video in Spanish, if it is dubbed, and to go on with the next one. */
    private class HeaderAdapter(private val hasDub: Boolean) : RecyclerView.Adapter<HeaderHolder>() {
        override fun getItemCount() = 1

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = HeaderHolder(
            SuggestionsHeaderBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        )

        override fun onBindViewHolder(holder: HeaderHolder, position: Int) {
            val switch = holder.binding.autoplay.autoplaySwitch
            val prefs = PreferenceManager.getDefaultSharedPreferences(switch.context)
            val key = switch.context.getString(R.string.auto_queue_key)
            switch.setText(R.string.autoplay_next)
            switch.setOnCheckedChangeListener(null)
            switch.isChecked = prefs.getBoolean(key, false)
            switch.setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(key, checked).apply() }

            holder.binding.sleepTimer.text = SleepTimer.label(switch.context)
            holder.binding.sleepTimer.setOnClickListener { SleepTimer.choose(it.context) }

            val dubbing = holder.binding.dubbingSwitch
            val originalKey = switch.context.getString(R.string.prefer_original_audio_key)
            dubbing.isVisible = hasDub
            dubbing.setOnCheckedChangeListener(null)
            dubbing.isChecked = !prefs.getBoolean(originalKey, true)
            dubbing.setOnCheckedChangeListener { _, checked -> prefs.edit().putBoolean(originalKey, !checked).apply() }
        }
    }

    private class HeaderHolder(val binding: SuggestionsHeaderBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        private const val ITEMS = "items"
        private const val HAS_DUB = "has_dub"

        /** Other services keep NewPipe's list, because ours only knows YouTube. */
        @JvmStatic
        fun of(info: StreamInfo): BaseFragment = if (info.serviceId == YOUTUBE_ID) {
            SuggestionsFragment().apply {
                arguments = Bundle().apply {
                    putSerializable(ITEMS, ArrayList(info.relatedItems.filterIsInstance<StreamInfoItem>()))
                    putBoolean(HAS_DUB, Spanish.hasDub(info))
                }
            }
        } else {
            RelatedItemsFragment.getInstance(info)
        }
    }
}
