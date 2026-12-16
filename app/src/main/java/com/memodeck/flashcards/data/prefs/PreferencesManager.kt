package com.memodeck.flashcards.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.memodeck.flashcards.model.StudyMode
import com.memodeck.flashcards.model.ThemePreference
import com.memodeck.flashcards.model.UserPreferencesState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "memodeck_prefs")

class PreferencesManager(private val context: Context) {

    private object Keys {
        val THEME = stringPreferencesKey("theme_preference")
        val SR_ENABLED = booleanPreferencesKey("spaced_repetition_enabled")
        val DEFAULT_MODE = stringPreferencesKey("default_study_mode")
        val NEW_LIMIT = intPreferencesKey("default_new_card_limit")
        val REVIEW_LIMIT = intPreferencesKey("default_review_limit")
        val TEXT_SCALE = floatPreferencesKey("card_text_scale")
        val ANIMATIONS = booleanPreferencesKey("animations_enabled")
        val REMINDERS = booleanPreferencesKey("reminders_enabled")
        val REMINDER_HOUR = intPreferencesKey("reminder_hour")
        val REMINDER_MINUTE = intPreferencesKey("reminder_minute")
        val STREAK = intPreferencesKey("current_streak")
        val LAST_STUDY_DAY = longPreferencesKey("last_study_day_epoch")
    }

    val preferencesFlow: Flow<UserPreferencesState> = context.dataStore.data.map { prefs ->
        val theme = runCatching {
            ThemePreference.valueOf(prefs[Keys.THEME] ?: ThemePreference.SYSTEM.name)
        }.getOrDefault(ThemePreference.SYSTEM)

        val defaultMode = runCatching {
            StudyMode.valueOf(prefs[Keys.DEFAULT_MODE] ?: StudyMode.SPACED_REPETITION.name)
        }.getOrDefault(StudyMode.SPACED_REPETITION)

        UserPreferencesState(
            themePreference = theme,
            spacedRepetitionEnabled = prefs[Keys.SR_ENABLED] ?: true,
            defaultStudyMode = defaultMode,
            defaultNewCardLimit = prefs[Keys.NEW_LIMIT] ?: 20,
            defaultReviewLimit = prefs[Keys.REVIEW_LIMIT] ?: 100,
            cardTextScale = prefs[Keys.TEXT_SCALE] ?: 1.0f,
            animationsEnabled = prefs[Keys.ANIMATIONS] ?: true,
            remindersEnabled = prefs[Keys.REMINDERS] ?: false,
            reminderHour = prefs[Keys.REMINDER_HOUR] ?: 19,
            reminderMinute = prefs[Keys.REMINDER_MINUTE] ?: 0,
            currentStreak = prefs[Keys.STREAK] ?: 0,
            lastStudyDayEpoch = prefs[Keys.LAST_STUDY_DAY] ?: -1L
        )
    }

    suspend fun setThemePreference(theme: ThemePreference) {
        context.dataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setSpacedRepetitionEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SR_ENABLED] = enabled }
    }

    suspend fun setDefaultStudyMode(mode: StudyMode) {
        context.dataStore.edit { it[Keys.DEFAULT_MODE] = mode.name }
    }

    suspend fun setDefaultNewCardLimit(limit: Int) {
        context.dataStore.edit { it[Keys.NEW_LIMIT] = limit.coerceIn(1, 999) }
    }

    suspend fun setDefaultReviewLimit(limit: Int) {
        context.dataStore.edit { it[Keys.REVIEW_LIMIT] = limit.coerceIn(1, 9999) }
    }

    suspend fun setCardTextScale(scale: Float) {
        context.dataStore.edit { it[Keys.TEXT_SCALE] = scale.coerceIn(0.8f, 1.6f) }
    }

    suspend fun setAnimationsEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.ANIMATIONS] = enabled }
    }

    suspend fun setRemindersEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.REMINDERS] = enabled }
    }

    suspend fun setReminderTime(hour: Int, minute: Int) {
        context.dataStore.edit {
            it[Keys.REMINDER_HOUR] = hour.coerceIn(0, 23)
            it[Keys.REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun recordStudyActivityToday(dayEpoch: Long) {
        context.dataStore.edit { prefs ->
            val lastDay = prefs[Keys.LAST_STUDY_DAY] ?: -1L
            val currentStreak = prefs[Keys.STREAK] ?: 0
            when {
                lastDay == dayEpoch -> Unit
                lastDay == dayEpoch - 1L -> {
                    prefs[Keys.STREAK] = currentStreak + 1
                    prefs[Keys.LAST_STUDY_DAY] = dayEpoch
                }
                else -> {
                    prefs[Keys.STREAK] = 1
                    prefs[Keys.LAST_STUDY_DAY] = dayEpoch
                }
            }
        }
    }
}
