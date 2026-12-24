package org.nebokrai.launcher.update

import android.content.Context

/** Hidden update settings: the test channel is switched by a long press on the version line in settings. */
object UpdatePrefs {
    private const val FILE = "nebokrai_update"
    private const val KEY_TEST = "test_channel"

    fun isTestChannel(context: Context): Boolean =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).getBoolean(KEY_TEST, false)

    fun setTestChannel(context: Context, on: Boolean) {
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean(KEY_TEST, on).apply()
    }
}
