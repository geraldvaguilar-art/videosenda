/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import androidx.core.view.isVisible
import androidx.viewpager.widget.ViewPager
import com.google.android.material.tabs.TabLayout
import java.util.function.IntSupplier
import org.schabi.newpipe.R

/**
 * The bar under a video. The suggested videos are what is normally seen, so they have no button:
 * comments and description open from the bar, and close by pressing their button again.
 */
object DetailBar {
    /** [suggestions] gives the position of the suggested videos, or -1 if they are not in the pager. */
    @JvmStatic
    fun setUp(bar: TabLayout, pager: ViewPager, suggestions: IntSupplier) {
        bar.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) = Unit
            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) {
                close(pager, suggestions.asInt)
            }
        })
    }

    /** To be called every time the tabs are created again. */
    @JvmStatic
    fun update(bar: TabLayout, suggestions: Int) {
        for (i in 0 until bar.tabCount) {
            val tab = bar.getTabAt(i) ?: continue
            if (i == suggestions) {
                // Empty, because TabLayout shows again any button with text or icon when selecting
                tab.text = null
                tab.icon = null
            } else if (suggestions >= 0) {
                tab.text = tab.contentDescription
                tab.setIcon(R.drawable.detail_bar_icon)
            }
            tab.view.isVisible = i != suggestions
        }
    }

    /** Goes back to the suggested videos. Returns false if they were already there. */
    @JvmStatic
    fun close(pager: ViewPager, suggestions: Int): Boolean {
        if (suggestions < 0 || !pager.isVisible || pager.currentItem == suggestions) return false
        pager.currentItem = suggestions
        return true
    }
}
