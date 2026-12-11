package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.alertPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "voltgrid_alert_prefs"
)

data class AlertPreferences(
    val notifyNegativePzu: Boolean = false,
    val notifyEmergencyFreq: Boolean = false
)

class AlertPreferencesRepository(private val context: Context) {

    private object Keys {
        val NOTIFY_NEGATIVE_PZU = booleanPreferencesKey("notify_negative_pzu")
        val NOTIFY_EMERGENCY_FREQ = booleanPreferencesKey("notify_emergency_freq")
    }

    val preferencesFlow: Flow<AlertPreferences> = context.alertPrefsDataStore.data.map { prefs ->
        AlertPreferences(
            notifyNegativePzu = prefs[Keys.NOTIFY_NEGATIVE_PZU] ?: false,
            notifyEmergencyFreq = prefs[Keys.NOTIFY_EMERGENCY_FREQ] ?: false
        )
    }

    suspend fun setNotifyNegativePzu(enabled: Boolean) {
        context.alertPrefsDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_NEGATIVE_PZU] = enabled
        }
    }

    suspend fun setNotifyEmergencyFreq(enabled: Boolean) {
        context.alertPrefsDataStore.edit { prefs ->
            prefs[Keys.NOTIFY_EMERGENCY_FREQ] = enabled
        }
    }
}
