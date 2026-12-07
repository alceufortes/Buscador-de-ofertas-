package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.model.StoreFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.radarDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "cupom_radar_prefs"
)

data class RadarPreferences(
    val autoScanEnabled: Boolean = true,
    val scanIntervalMinutes: Int = 15,
    val notifyAllNewDiscounts: Boolean = true,
    val notifyCoupons: Boolean = true,
    val notifyFlashDeals: Boolean = true,
    val minNotifyDiscount: Int = 15,
    val monitoredStoreKeys: Set<String> = StoreFilter.monitoredStores.map { it.key }.toSet()
)

class UserPreferencesRepository(private val context: Context) {
    private object Keys {
        val AUTO_SCAN_ENABLED = booleanPreferencesKey("auto_scan_enabled")
        val SCAN_INTERVAL_MINUTES = intPreferencesKey("scan_interval_minutes")
        val NOTIFY_ALL_NEW = booleanPreferencesKey("notify_all_new")
        val NOTIFY_COUPONS = booleanPreferencesKey("notify_coupons")
        val NOTIFY_FLASH = booleanPreferencesKey("notify_flash")
        val MIN_NOTIFY_DISCOUNT = intPreferencesKey("min_notify_discount")
        val MONITORED_STORES = stringSetPreferencesKey("monitored_stores")
    }

    private val defaultStores = StoreFilter.monitoredStores.map { it.key }.toSet()

    val preferencesFlow: Flow<RadarPreferences> = context.radarDataStore.data.map { prefs ->
        RadarPreferences(
            autoScanEnabled = prefs[Keys.AUTO_SCAN_ENABLED] ?: true,
            scanIntervalMinutes = prefs[Keys.SCAN_INTERVAL_MINUTES] ?: 15,
            notifyAllNewDiscounts = prefs[Keys.NOTIFY_ALL_NEW] ?: true,
            notifyCoupons = prefs[Keys.NOTIFY_COUPONS] ?: true,
            notifyFlashDeals = prefs[Keys.NOTIFY_FLASH] ?: true,
            minNotifyDiscount = prefs[Keys.MIN_NOTIFY_DISCOUNT] ?: 15,
            monitoredStoreKeys = prefs[Keys.MONITORED_STORES] ?: defaultStores
        )
    }

    suspend fun setAutoScanEnabled(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.AUTO_SCAN_ENABLED] = enabled }
    }

    suspend fun setScanIntervalMinutes(minutes: Int) {
        context.radarDataStore.edit { it[Keys.SCAN_INTERVAL_MINUTES] = minutes.coerceIn(15, 360) }
    }

    suspend fun setNotifyAllNewDiscounts(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.NOTIFY_ALL_NEW] = enabled }
    }

    suspend fun setNotifyCoupons(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.NOTIFY_COUPONS] = enabled }
    }

    suspend fun setNotifyFlashDeals(enabled: Boolean) {
        context.radarDataStore.edit { it[Keys.NOTIFY_FLASH] = enabled }
    }

    suspend fun setMinNotifyDiscount(percent: Int) {
        context.radarDataStore.edit { it[Keys.MIN_NOTIFY_DISCOUNT] = percent.coerceIn(5, 80) }
    }

    suspend fun toggleMonitoredStore(storeKey: String) {
        context.radarDataStore.edit { prefs ->
            val current = prefs[Keys.MONITORED_STORES]?.toMutableSet() ?: defaultStores.toMutableSet()
            if (storeKey in current && current.size > 1) {
                current.remove(storeKey)
            } else {
                current.add(storeKey)
            }
            prefs[Keys.MONITORED_STORES] = current
        }
    }
}
