package com.kaamwalikhata.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.store: DataStore<Preferences> by preferencesDataStore(name = "settings")

/** Settings live in DataStore, not Room (spec 2.7). */
data class Settings(
    val languageChosen: Boolean = false,
    /** "en" or "hi"; mirrors the per-app locale so background work can localise text. */
    val lang: String = "",
    val userName: String = "",
    val eveningOn: Boolean = true,
    /** Minutes after midnight, default 8:00 PM. */
    val eveningMinutes: Int = 20 * 60,
    val paydayOn: Boolean = true,
    val paydayDay: Int = 1,
    val lockOn: Boolean = false,
    val lastExportAt: Long = 0,
    val coachDone: Boolean = false,
    val notifAsked: Boolean = false,
    val notifBannerAt: Long = 0,
    val recapSeenMonth: Int = 0,
    val chimeOn: Boolean = false,
)

class SettingsStore(private val context: Context) {
    private object K {
        val languageChosen = booleanPreferencesKey("language_chosen")
        val lang = stringPreferencesKey("lang")
        val userName = stringPreferencesKey("user_name")
        val eveningOn = booleanPreferencesKey("evening_on")
        val eveningMinutes = intPreferencesKey("evening_minutes")
        val paydayOn = booleanPreferencesKey("payday_on")
        val paydayDay = intPreferencesKey("payday_day")
        val lockOn = booleanPreferencesKey("lock_on")
        val lastExportAt = longPreferencesKey("last_export_at")
        val coachDone = booleanPreferencesKey("coach_done")
        val notifAsked = booleanPreferencesKey("notif_asked")
        val notifBannerAt = longPreferencesKey("notif_banner_at")
        val recapSeenMonth = intPreferencesKey("recap_seen_month")
        val chimeOn = booleanPreferencesKey("chime_on")
    }

    val flow: Flow<Settings> = context.store.data.map { p ->
        Settings(
            languageChosen = p[K.languageChosen] ?: false,
            lang = p[K.lang] ?: "",
            userName = p[K.userName] ?: "",
            eveningOn = p[K.eveningOn] ?: true,
            eveningMinutes = p[K.eveningMinutes] ?: (20 * 60),
            paydayOn = p[K.paydayOn] ?: true,
            paydayDay = p[K.paydayDay] ?: 1,
            lockOn = p[K.lockOn] ?: false,
            lastExportAt = p[K.lastExportAt] ?: 0,
            coachDone = p[K.coachDone] ?: false,
            notifAsked = p[K.notifAsked] ?: false,
            notifBannerAt = p[K.notifBannerAt] ?: 0,
            recapSeenMonth = p[K.recapSeenMonth] ?: 0,
            chimeOn = p[K.chimeOn] ?: false,
        )
    }

    suspend fun get(): Settings = flow.first()

    suspend fun setLanguage(lang: String) = context.store.edit { it[K.languageChosen] = true; it[K.lang] = lang }
    suspend fun setUserName(v: String) = context.store.edit { it[K.userName] = v.trim() }
    suspend fun setEvening(on: Boolean, minutes: Int) = context.store.edit { it[K.eveningOn] = on; it[K.eveningMinutes] = minutes }
    suspend fun setPayday(on: Boolean, day: Int) = context.store.edit { it[K.paydayOn] = on; it[K.paydayDay] = day.coerceIn(1, 28) }
    suspend fun setLock(on: Boolean) = context.store.edit { it[K.lockOn] = on }
    suspend fun setLastExport(at: Long) = context.store.edit { it[K.lastExportAt] = at }
    suspend fun setCoachDone() = context.store.edit { it[K.coachDone] = true }
    suspend fun setNotifAsked() = context.store.edit { it[K.notifAsked] = true }
    suspend fun setNotifBanner(at: Long) = context.store.edit { it[K.notifBannerAt] = at }
    suspend fun setRecapSeen(month: Int) = context.store.edit { it[K.recapSeenMonth] = month }
    suspend fun setChime(on: Boolean) = context.store.edit { it[K.chimeOn] = on }
    suspend fun clear() = context.store.edit { it.clear() }
}
