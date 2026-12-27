/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.viewModels
import androidx.recyclerview.widget.GridLayoutManager
import com.google.android.material.snackbar.Snackbar
import org.schabi.newpipe.BaseFragment
import org.schabi.newpipe.R
import org.schabi.newpipe.databinding.FragmentHomeBinding
import org.schabi.newpipe.error.ErrorInfo
import org.schabi.newpipe.error.ErrorPanelHelper
import org.schabi.newpipe.error.UserAction
import org.schabi.newpipe.info_list.dialog.InfoItemDialog
import org.schabi.newpipe.info_list.dialog.StreamDialogEntry
import org.schabi.newpipe.util.NavigationHelper

/** «Para ti»: the first screen, with videos chosen from what was watched. */
class HomeFragment :
    BaseFragment(),
    HomeAdapter.Listener {

    private val viewModel: HomeViewModel by viewModels()
    private var binding: FragmentHomeBinding? = null
    private var errorPanel: ErrorPanelHelper? = null
    private lateinit var importer: HistoryImporter
    private var edition = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        importer = HistoryImporter(this) { viewModel.refresh() }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View = FragmentHomeBinding.inflate(inflater, container, false).also { binding = it }.root

    override fun onViewCreated(rootView: View, savedInstanceState: Bundle?) {
        super.onViewCreated(rootView, savedInstanceState)
        val binding = binding ?: return
        val adapter = HomeAdapter(this)
        val columns = (resources.configuration.screenWidthDp / COLUMN_DP).coerceAtLeast(1)
        binding.videos.layoutManager = GridLayoutManager(requireContext(), columns)
        binding.videos.adapter = adapter
        binding.refresh.setOnRefreshListener { viewModel.refresh() }
        binding.importHistory.setOnClickListener { importer.start() }
        errorPanel = ErrorPanelHelper(this, rootView) { viewModel.refresh() }
        edition = viewModel.state.value?.edition ?: 0

        viewModel.state.observe(viewLifecycleOwner) { state ->
            val empty = state.videos.isEmpty()
            adapter.submitList(state.videos) {
                if (state.edition != edition) {
                    edition = state.edition
                    this.binding?.videos?.scrollToPosition(0)
                }
            }
            binding.refresh.isRefreshing = state.loading
            binding.empty.isVisible = empty && !state.loading && state.error == null
            binding.emptyText.setText(if (state.hasTastes) R.string.para_ti_no_videos else R.string.para_ti_empty)
            binding.importHistory.isVisible = !state.hasTastes
            showError(state.error, empty)
        }
    }

    private fun showError(error: Throwable?, empty: Boolean) {
        if (error == null) {
            errorPanel?.hide()
        } else if (empty) {
            errorPanel?.showError(ErrorInfo(error, UserAction.REQUESTED_FEED, "Para ti", YOUTUBE_ID))
        } else {
            // The previous videos are still there
            Snackbar.make(requireView(), R.string.para_ti_not_updated, Snackbar.LENGTH_LONG).show()
            requireView().post { viewModel.errorShown() }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshIfOld()
    }

    override fun onDestroyView() {
        errorPanel?.dispose()
        errorPanel = null
        binding?.videos?.adapter = null
        binding = null
        super.onDestroyView()
    }

    override fun onOpen(video: Video) {
        NavigationHelper.openVideoDetailFragment(requireContext(), fm, YOUTUBE_ID, video.url, video.title, null, false)
    }

    override fun onChannel(video: Video) {
        video.channelUrl?.let { NavigationHelper.openChannelFragment(this, video.toStreamInfoItem(), it) }
    }

    override fun onSeen(video: Video) = viewModel.onSeen(video)

    override fun onMenu(video: Video) {
        InfoItemDialog.Builder(requireActivity(), requireContext(), this, video.toStreamInfoItem(), false)
            .addEntry(StreamDialogEntry(R.string.not_interested) { _, _ -> hide(video) })
            .addDefaultBeginningEntries()
            .addDefaultEndEntries()
            .create()
            .show()
    }

    private fun hide(video: Video) {
        val position = viewModel.hide(video)
        val view = view ?: return
        Snackbar.make(view, R.string.not_interested_done, UNDO_MILLIS)
            .setAction(R.string.undo) { viewModel.undoHide(video, position) }
            .show()
    }

    private companion object {
        const val UNDO_MILLIS = 7000

        /** Two videos side by side need a tablet or the phone on its side. */
        const val COLUMN_DP = 360
    }
}
