package com.tungsten.fcl.xerox

import android.app.Activity
import android.content.Context
import androidx.appcompat.app.AlertDialog
import com.tungsten.fcl.R

/**
 * One build for both phones and tablets.
 *
 * DEFAULT = the app behaves exactly as it did originally (works on phone + tablet, nothing is
 * adjusted). MOBILE / TABLET are optional performance/layout profiles the user may pick manually
 * from Settings. There is no first-launch prompt and no hardware auto-detection.
 */
object XeroxDeviceMode {
    const val PREF_KEY = "xerox_device_mode"
    const val DEFAULT = "default"
    const val MOBILE = "mobile"
    const val TABLET = "tablet"

    @JvmStatic
    fun getMode(context: Context): String {
        val value = context.getSharedPreferences("launcher", Context.MODE_PRIVATE)
            .getString(PREF_KEY, DEFAULT)
        return if (value == MOBILE || value == TABLET) value else DEFAULT
    }

    @JvmStatic
    fun isTablet(context: Context): Boolean = getMode(context) == TABLET

    @JvmStatic
    fun isMobile(context: Context): Boolean = getMode(context) == MOBILE

    /** True when the user explicitly picked Mobile or Tablet (i.e. not the default profile). */
    @JvmStatic
    fun isCustomProfile(context: Context): Boolean = getMode(context) != DEFAULT

    @JvmStatic
    fun showChooser(activity: Activity) {
        if (activity.isFinishing || activity.isDestroyed) return
        val prefs = activity.getSharedPreferences("launcher", Context.MODE_PRIVATE)
        val values = arrayOf(DEFAULT, MOBILE, TABLET)
        val labels = arrayOf(
            activity.getString(R.string.xerox_device_mode_default),
            activity.getString(R.string.xerox_device_mode_mobile),
            activity.getString(R.string.xerox_device_mode_tablet)
        )
        val checked = values.indexOf(getMode(activity)).coerceAtLeast(0)
        // The choice is saved the moment an item is tapped, so nothing depends on a
        // confirm button being visible or responding.
        AlertDialog.Builder(activity)
            .setTitle(R.string.xerox_device_mode_title)
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                prefs.edit().putString(PREF_KEY, values[which]).apply()
                dialog.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
