package com.ssbprep.core.data.prefs

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.ssbprep.core.designsystem.theme.ThemeMode
import com.ssbprep.core.model.Gender
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

data class Countdown(val label: String, val epochDay: Long)

data class Settings(
    val themeMode: ThemeMode = ThemeMode.System,
    val soundOn: Boolean = true,
    val dossierGender: Gender? = null,
    val countdown: Countdown? = null,
    val answerInApp: Boolean = false,
    /** Debug builds only: run test timers 100x faster for QA. Ignored in release. */
    val fastTimers: Boolean = false,
)

/** Small per-device preferences. Nothing sensitive is stored here. */
@Singleton
class AppPrefs @Inject constructor(private val store: DataStore<Preferences>) {

    private object Keys {
        val theme = stringPreferencesKey("theme")
        val sound = booleanPreferencesKey("sound")
        val gender = stringPreferencesKey("dossier_gender")
        val cdLabel = stringPreferencesKey("countdown_label")
        val cdDay = longPreferencesKey("countdown_day")
        val answerInApp = booleanPreferencesKey("answer_in_app")
        val fastTimers = booleanPreferencesKey("debug_fast_timers")
    }

    val settings: Flow<Settings> = store.data.map { p ->
        Settings(
            themeMode = p[Keys.theme]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.System,
            soundOn = p[Keys.sound] ?: true,
            dossierGender = p[Keys.gender]?.let { runCatching { Gender.valueOf(it) }.getOrNull() },
            countdown = p[Keys.cdDay]?.let { day -> Countdown(p[Keys.cdLabel] ?: "SSB", day) },
            answerInApp = p[Keys.answerInApp] ?: false,
            fastTimers = com.ssbprep.BuildConfig.DEBUG && (p[Keys.fastTimers] ?: false),
        )
    }

    suspend fun setTheme(mode: ThemeMode) = store.edit { it[Keys.theme] = mode.name }
    suspend fun setSound(on: Boolean) = store.edit { it[Keys.sound] = on }
    suspend fun setDossierGender(g: Gender) = store.edit { it[Keys.gender] = g.name }
    suspend fun setAnswerInApp(on: Boolean) = store.edit { it[Keys.answerInApp] = on }
    suspend fun setFastTimers(on: Boolean) = store.edit { it[Keys.fastTimers] = on }
    suspend fun setCountdown(c: Countdown?) = store.edit {
        if (c == null) {
            it.remove(Keys.cdLabel); it.remove(Keys.cdDay)
        } else {
            it[Keys.cdLabel] = c.label.take(40); it[Keys.cdDay] = c.epochDay
        }
    }
    suspend fun clearAll() = store.edit { it.clear() }
}
