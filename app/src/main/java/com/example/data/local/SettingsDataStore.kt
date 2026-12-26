package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.UserSettings
import com.example.data.model.WidgetThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "svitlo_user_settings"
)

class SettingsDataStore(private val context: Context) {

    private object Keys {
        val REGION_ID = stringPreferencesKey("region_id")
        val CUSTOM_CITY_NAME = stringPreferencesKey("custom_city_name")
        val QUEUE_ID = stringPreferencesKey("queue_id")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val ALERT_LEAD_MINUTES = intPreferencesKey("alert_lead_minutes")
        val NOTIFY_POSSIBLE = booleanPreferencesKey("notify_possible")
        val AUTO_REFRESH_MINUTES = intPreferencesKey("auto_refresh_minutes")
        val WIDGET_THEME = stringPreferencesKey("widget_theme")
    }

    val settingsFlow: Flow<UserSettings> = context.settingsDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.WIDGET_THEME] ?: WidgetThemeMode.DARK.name
        val theme = runCatching { WidgetThemeMode.valueOf(themeStr) }.getOrDefault(WidgetThemeMode.DARK)
        UserSettings(
            regionId = prefs[Keys.REGION_ID] ?: "kyiv",
            customCityName = prefs[Keys.CUSTOM_CITY_NAME] ?: "",
            queueId = prefs[Keys.QUEUE_ID] ?: "1.1",
            notificationsEnabled = prefs[Keys.NOTIFICATIONS_ENABLED] ?: true,
            alertLeadMinutes = (prefs[Keys.ALERT_LEAD_MINUTES] ?: 30).coerceIn(1, 180),
            notifyPossibleOutages = prefs[Keys.NOTIFY_POSSIBLE] ?: false,
            autoRefreshMinutes = prefs[Keys.AUTO_REFRESH_MINUTES] ?: 30,
            widgetThemeMode = theme
        )
    }

    suspend fun getSettings(): UserSettings = settingsFlow.first()

    suspend fun updateRegion(regionId: String, customCityName: String = "") {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.REGION_ID] = regionId
            prefs[Keys.CUSTOM_CITY_NAME] = customCityName.trim()
        }
    }

    suspend fun updateQueue(queueId: String) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.QUEUE_ID] = queueId
        }
    }

    suspend fun updateNotificationsEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIFICATIONS_ENABLED] = enabled
        }
    }

    suspend fun updateAlertLeadMinutes(minutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.ALERT_LEAD_MINUTES] = minutes.coerceIn(1, 180)
        }
    }

    suspend fun updateNotifyPossible(enabled: Boolean) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_POSSIBLE] = enabled
        }
    }

    suspend fun updateAutoRefreshMinutes(minutes: Int) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.AUTO_REFRESH_MINUTES] = minutes.coerceIn(15, 180)
        }
    }

    suspend fun updateWidgetTheme(mode: WidgetThemeMode) {
        context.settingsDataStore.edit { prefs ->
            prefs[Keys.WIDGET_THEME] = mode.name
        }
    }
}
