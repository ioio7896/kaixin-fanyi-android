package com.localtranslate.hymt2.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class AppThemeMode(val displayName: String) {
    MODERN_AI("靛蓝 · 跟随系统"),
    MATERIAL_YOU("青绿 · 跟随系统"),
    CYBER_DARK("深夜 · 始终深色"),
}

private val Context.translationSettings by preferencesDataStore(name = "translation-settings")

class TranslationPreferences(context: Context) {
    private val store = context.applicationContext.translationSettings

    val languages: Flow<Pair<String, String>> = store.data.map { preferences ->
        val source = preferences[SOURCE_LANGUAGE] ?: DEFAULT_SOURCE_LANGUAGE
        val target = preferences[TARGET_LANGUAGE] ?: DEFAULT_TARGET_LANGUAGE
        source to if (source != target) target else if (source == "中文") "英语" else "中文"
    }

    val themeMode: Flow<AppThemeMode> = store.data.map { preferences ->
        val raw = preferences[THEME_MODE] ?: AppThemeMode.MODERN_AI.name
        runCatching { AppThemeMode.valueOf(raw) }.getOrDefault(AppThemeMode.MODERN_AI)
    }

    suspend fun setLanguages(source: String, target: String) {
        store.edit {
            it[SOURCE_LANGUAGE] = source
            it[TARGET_LANGUAGE] = target
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        store.edit { preferences -> preferences[THEME_MODE] = mode.name }
    }

    private companion object {
        val SOURCE_LANGUAGE = stringPreferencesKey("source_language")
        val TARGET_LANGUAGE = stringPreferencesKey("target_language")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        const val DEFAULT_SOURCE_LANGUAGE = "英语"
        const val DEFAULT_TARGET_LANGUAGE = "中文"
    }
}

