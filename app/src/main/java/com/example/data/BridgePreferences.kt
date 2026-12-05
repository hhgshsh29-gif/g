package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.bridgeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "bridge_module_permissions"
)

data class HardwarePermissionsState(
    val allowSensors: Boolean = false,
    val allowLocation: Boolean = false,
    val allowTorch: Boolean = false
)

class BridgePreferences(private val context: Context) {
    private object Keys {
        val ALLOW_SENSORS = booleanPreferencesKey("allow_sensors")
        val ALLOW_LOCATION = booleanPreferencesKey("allow_location")
        val ALLOW_TORCH = booleanPreferencesKey("allow_torch")
    }

    val hardwarePermissions: Flow<HardwarePermissionsState> =
        context.bridgeDataStore.data.map { prefs ->
            HardwarePermissionsState(
                allowSensors = prefs[Keys.ALLOW_SENSORS] ?: false,
                allowLocation = prefs[Keys.ALLOW_LOCATION] ?: false,
                allowTorch = prefs[Keys.ALLOW_TORCH] ?: false
            )
        }

    suspend fun setAllowSensors(enabled: Boolean) {
        context.bridgeDataStore.edit { it[Keys.ALLOW_SENSORS] = enabled }
    }

    suspend fun setAllowLocation(enabled: Boolean) {
        context.bridgeDataStore.edit { it[Keys.ALLOW_LOCATION] = enabled }
    }

    suspend fun setAllowTorch(enabled: Boolean) {
        context.bridgeDataStore.edit { it[Keys.ALLOW_TORCH] = enabled }
    }
}
