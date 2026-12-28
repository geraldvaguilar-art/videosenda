/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.app.Activity
import android.content.Context
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.edit
import androidx.preference.PreferenceManager
import org.schabi.newpipe.R
import org.schabi.newpipe.player.Player
import org.schabi.newpipe.player.playqueue.PlayQueue
import org.schabi.newpipe.util.PermissionHelper

/** The floating window: how big it starts, and whether it opens by itself when leaving the app. */
object PopupSetup {
    private const val SIZE_DONE_KEY = "videosenda_popup_size"
    private const val ASKED_KEY = "videosenda_popup_asked"

    /** The window was opened by leaving the app, not with its button. */
    private var openedOnExit = false

    @JvmStatic
    fun onExit() {
        openedOnExit = true
    }

    /**
     * Choosing where to save a download opens another app, but it is not leaving this one. Android
     * hides the floating windows there, so only the audio goes on until coming back.
     */
    @JvmStatic
    fun isDownloading(activity: AppCompatActivity) = activity.supportFragmentManager.findFragmentByTag("downloadDialog") != null

    /**
     * Whether to take the video out of the window: it only opened when leaving the app, and the page
     * still shows the same videos ([shown]) and not those of a link that was just opened.
     */
    @JvmStatic
    fun shouldReturn(player: Player?, shown: PlayQueue?): Boolean {
        val opened = openedOnExit
        openedOnExit = false
        return opened && shown != null && player?.popupPlayerSelected() == true &&
            !player.exoPlayerIsNull() && shown.equalStreams(player.playQueue)
    }

    /** The size that was remembered is forgotten once if it is smaller than the new normal one. */
    fun enlargeOnce(context: Context) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(context)
        if (prefs.getBoolean(SIZE_DONE_KEY, false)) return
        val widthKey = context.getString(R.string.popup_saved_width_key)
        prefs.edit {
            if (prefs.getFloat(widthKey, 0f) < context.resources.getDimension(R.dimen.popup_default_width)) {
                remove(widthKey)
                remove(context.getString(R.string.popup_saved_x_key))
                remove(context.getString(R.string.popup_saved_y_key))
            }
            putBoolean(SIZE_DONE_KEY, true)
        }
    }

    /** Asks only the first time that a video is opened. Afterwards it is in the settings. */
    @JvmStatic
    fun askOnce(activity: Activity) {
        val prefs = PreferenceManager.getDefaultSharedPreferences(activity)
        if (activity.isFinishing || prefs.getBoolean(ASKED_KEY, false)) return
        prefs.edit { putBoolean(ASKED_KEY, true) }

        val exitKey = activity.getString(R.string.minimize_on_exit_key)
        val popup = activity.getString(R.string.minimize_on_exit_popup_key)
        if (prefs.getString(exitKey, null) == popup) return
        AlertDialog.Builder(activity)
            .setTitle(R.string.popup_on_exit)
            .setMessage(R.string.popup_on_exit_help)
            .setPositiveButton(R.string.popup_on_exit_yes) { _, _ ->
                prefs.edit { putString(exitKey, popup) }
                if (!Settings.canDrawOverlays(activity)) PermissionHelper.checkSystemAlertWindowPermission(activity)
            }
            .setNegativeButton(R.string.popup_on_exit_no, null)
            .show()
    }
}
