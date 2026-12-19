package com.example.myrealtimechatapp.util

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

class ThemeManager(context: Context) {

    private val prefs = context.getSharedPreferences("app_theme_prefs", Context.MODE_PRIVATE)

    private val _currentTheme = MutableStateFlow(getSavedTheme())
    val currentTheme: StateFlow<ThemeMode> = _currentTheme.asStateFlow()

    private fun getSavedTheme(): ThemeMode {
        val name = prefs.getString("selected_theme_mode", ThemeMode.SYSTEM.name)
        return try {
            ThemeMode.valueOf(name ?: ThemeMode.SYSTEM.name)
        } catch (_: Exception) {
            ThemeMode.SYSTEM
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("selected_theme_mode", mode.name).apply()
        _currentTheme.value = mode
    }
}
