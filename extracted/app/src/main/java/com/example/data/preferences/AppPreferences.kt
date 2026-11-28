package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.domain.model.AppThemePalette
import com.example.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.security.MessageDigest

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "almamo_prefs")

data class PrinterConfig(
    val mode: String = "A4_PDF", // THERMAL_WIFI, THERMAL_BT, THERMAL_USB, A4_PDF
    val paperWidthMm: Int = 80, // 58 or 80
    val wifiIp: String = "192.168.1.100",
    val wifiPort: Int = 9100,
    val bluetoothAddress: String = "",
    val bluetoothName: String = ""
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PALETTE = stringPreferencesKey("theme_palette")
        val PIN_HASH = stringPreferencesKey("pin_hash")
        val BIOMETRIC_ENABLED = booleanPreferencesKey("biometric_enabled")
        val INVOICE_COUNTER = intPreferencesKey("invoice_counter")
        val PRINTER_MODE = stringPreferencesKey("printer_mode")
        val PAPER_WIDTH_MM = intPreferencesKey("paper_width_mm")
        val PRINTER_WIFI_IP = stringPreferencesKey("printer_wifi_ip")
        val PRINTER_WIFI_PORT = intPreferencesKey("printer_wifi_port")
        val PRINTER_BT_ADDRESS = stringPreferencesKey("printer_bt_address")
        val PRINTER_BT_NAME = stringPreferencesKey("printer_bt_name")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at")
        val LAST_SYNC_AT = longPreferencesKey("last_sync_at")
    }

    val themeMode: Flow<ThemeMode> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_MODE]
        ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.LIGHT
    }

    val themePalette: Flow<AppThemePalette> = context.dataStore.data.map { prefs ->
        val raw = prefs[Keys.THEME_PALETTE]
        if (raw != null) {
            AppThemePalette.fromString(raw)
        } else {
            when (prefs[Keys.THEME_MODE]) {
                ThemeMode.DARK.name -> AppThemePalette.MIDNIGHT_CARBON
                else -> AppThemePalette.DAYLIGHT_SLATE
            }
        }
    }

    val hasPinLock: Flow<Boolean> = context.dataStore.data.map { prefs ->
        !prefs[Keys.PIN_HASH].isNullOrBlank()
    }

    val biometricEnabled: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[Keys.BIOMETRIC_ENABLED] ?: false
    }

    val printerConfig: Flow<PrinterConfig> = context.dataStore.data.map { prefs ->
        PrinterConfig(
            mode = prefs[Keys.PRINTER_MODE] ?: "A4_PDF",
            paperWidthMm = prefs[Keys.PAPER_WIDTH_MM] ?: 80,
            wifiIp = prefs[Keys.PRINTER_WIFI_IP] ?: "192.168.1.100",
            wifiPort = prefs[Keys.PRINTER_WIFI_PORT] ?: 9100,
            bluetoothAddress = prefs[Keys.PRINTER_BT_ADDRESS] ?: "",
            bluetoothName = prefs[Keys.PRINTER_BT_NAME] ?: ""
        )
    }

    val lastBackupAt: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_BACKUP_AT] ?: 0L }
    val lastSyncAt: Flow<Long> = context.dataStore.data.map { it[Keys.LAST_SYNC_AT] ?: 0L }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
            prefs[Keys.THEME_PALETTE] = when (mode) {
                ThemeMode.DARK -> AppThemePalette.MIDNIGHT_CARBON.name
                ThemeMode.LIGHT -> AppThemePalette.DAYLIGHT_SLATE.name
                ThemeMode.SYSTEM -> AppThemePalette.SYSTEM_AUTO.name
            }
        }
    }

    suspend fun setThemePalette(palette: AppThemePalette) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_PALETTE] = palette.name
            prefs[Keys.THEME_MODE] = when (palette) {
                AppThemePalette.MIDNIGHT_CARBON -> ThemeMode.DARK.name
                AppThemePalette.SYSTEM_AUTO -> ThemeMode.SYSTEM.name
                else -> ThemeMode.LIGHT.name
            }
        }
    }

    suspend fun setPin(pin: String?) {
        context.dataStore.edit { prefs ->
            if (pin.isNullOrBlank()) {
                prefs.remove(Keys.PIN_HASH)
                prefs[Keys.BIOMETRIC_ENABLED] = false
            } else {
                prefs[Keys.PIN_HASH] = hashPin(pin)
            }
        }
    }

    suspend fun verifyPin(pin: String): Boolean {
        val stored = context.dataStore.data.first()[Keys.PIN_HASH] ?: return true
        return stored == hashPin(pin)
    }

    suspend fun setBiometricEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.BIOMETRIC_ENABLED] = enabled }
    }

    suspend fun nextInvoiceNumber(devicePrefix: String): String {
        var nextNum = 1
        context.dataStore.edit { prefs ->
            val current = prefs[Keys.INVOICE_COUNTER] ?: 0
            nextNum = current + 1
            prefs[Keys.INVOICE_COUNTER] = nextNum
        }
        val cleanPrefix = devicePrefix.ifBlank { "A" }
        return "$cleanPrefix-${nextNum.toString().padStart(4, '0')}"
    }

    suspend fun updatePrinterConfig(config: PrinterConfig) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PRINTER_MODE] = config.mode
            prefs[Keys.PAPER_WIDTH_MM] = config.paperWidthMm
            prefs[Keys.PRINTER_WIFI_IP] = config.wifiIp
            prefs[Keys.PRINTER_WIFI_PORT] = config.wifiPort
            prefs[Keys.PRINTER_BT_ADDRESS] = config.bluetoothAddress
            prefs[Keys.PRINTER_BT_NAME] = config.bluetoothName
        }
    }

    suspend fun recordBackupTime(timeMillis: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[Keys.LAST_BACKUP_AT] = timeMillis }
    }

    suspend fun recordSyncTime(timeMillis: Long = System.currentTimeMillis()) {
        context.dataStore.edit { it[Keys.LAST_SYNC_AT] = timeMillis }
    }

    private fun hashPin(pin: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest("almamo:$pin".toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}
