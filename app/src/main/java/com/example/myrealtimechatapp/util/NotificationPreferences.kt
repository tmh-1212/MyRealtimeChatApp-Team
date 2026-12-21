package com.example.myrealtimechatapp.util

import android.content.Context

object NotificationPreferences {
    private const val PREFERENCES = "notification_preferences"
    private const val SHOW_PREVIEW = "show_preview"

    fun showPreview(context: Context): Boolean =
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .getBoolean(SHOW_PREVIEW, true)

    fun setShowPreview(context: Context, show: Boolean) {
        context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(SHOW_PREVIEW, show)
            .apply()
    }
}
