/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.Context
import android.content.res.ColorStateList
import androidx.annotation.ColorInt
import androidx.core.content.edit
import androidx.core.graphics.ColorUtils
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R
import org.schabi.newpipe.settings.tabs.Tab
import org.schabi.newpipe.settings.tabs.TabsManager

/** How VideoSenda looks from the start: its tabs, at the bottom, and a black background. */
object HomeSetup {
    private const val DONE_KEY = "videosenda_home_setup"

    /**
     * Restoring a NewPipe backup erases all settings, this mark included, so it is done again.
     * After that, whatever is changed in the settings is respected.
     */
    @JvmStatic
    fun applyOnce(context: Context) {
        PopupSetup.enlargeOnce(context)
        Autoplay.enableOnce(context)
        Spanish.dubOnce(context)
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getBoolean(DONE_KEY, false)) return

        val dark = context.getString(R.string.dark_theme_key)
        val black = context.getString(R.string.black_theme_key)
        val themeKey = context.getString(R.string.theme_key)

        // The tabs with a chosen channel, playlist or group are kept after ours
        val tabsManager = TabsManager.getManager(context)
        val tabs = tabsManager.defaultTabs +
            tabsManager.tabs.filter { it is Tab.ChannelTab || it is Tab.PlaylistTab || it is Tab.FeedGroupTab }
        tabsManager.saveTabs(tabs)

        prefs.edit {
            putBoolean(context.getString(R.string.main_tabs_position_key), true)
            putString(context.getString(R.string.night_theme_key), black)
            if (prefs.getString(themeKey, null) == dark) putString(themeKey, black)
            putBoolean(DONE_KEY, true)
        }
    }

    /** The name of the tab, short enough for the bottom bar. */
    @JvmStatic
    fun getLabel(tab: Tab, context: Context): String = if (tab is Tab.BookmarksTab) {
        context.getString(R.string.tab_lists)
    } else {
        tab.getTabName(context)
    }

    @JvmStatic
    fun getBottomBarColors(@ColorInt color: Int): ColorStateList = ColorStateList(
        arrayOf(intArrayOf(android.R.attr.state_selected), intArrayOf()),
        intArrayOf(color, ColorUtils.setAlphaComponent(color, 150))
    )
}
