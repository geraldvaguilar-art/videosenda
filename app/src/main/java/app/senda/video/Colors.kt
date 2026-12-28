/*
 * SPDX-FileCopyrightText: 2026 VideoSenda contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 */

package app.senda.video

import android.content.Context
import android.graphics.Color
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.drawable.LayerDrawable
import android.widget.SeekBar
import androidx.annotation.ColorInt
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import org.schabi.newpipe.R
import org.schabi.newpipe.util.ThemeHelper

/** VideoSenda's colors, where NewPipe sets its own in the code. */
object Colors {
    /** Ours for YouTube; the other services keep their color, softened as in NewPipe. */
    @JvmStatic
    @ColorInt
    fun subscribeBackground(context: Context): Int {
        val primary = ThemeHelper.resolveColorFromAttr(context, R.attr.colorPrimary)
        return if (primary == ContextCompat.getColor(context, R.color.videosenda_green)) {
            ThemeHelper.resolveColorFromAttr(context, androidx.appcompat.R.attr.colorControlActivated)
        } else {
            ColorUtils.blendARGB(
                primary,
                ContextCompat.getColor(context, R.color.subscribed_background_color),
                0.35f
            )
        }
    }

    /** The bar over the video, where the green would not be seen in either mode. */
    @JvmStatic
    fun tintSeekBar(seekBar: SeekBar) {
        val orange = tint(ContextCompat.getColor(seekBar.context, R.color.videosenda_orange))
        seekBar.thumb?.colorFilter = orange
        val track = seekBar.progressDrawable as? LayerDrawable ?: return
        track.findDrawableByLayerId(android.R.id.background)?.colorFilter = tint(translucentWhite(100))
        track.findDrawableByLayerId(android.R.id.secondaryProgress)?.colorFilter = tint(translucentWhite(140))
        track.findDrawableByLayerId(android.R.id.progress)?.colorFilter = orange
    }

    @ColorInt
    private fun translucentWhite(alpha: Int) = ColorUtils.setAlphaComponent(Color.WHITE, alpha)

    private fun tint(@ColorInt color: Int) = PorterDuffColorFilter(color, PorterDuff.Mode.SRC_IN)
}
