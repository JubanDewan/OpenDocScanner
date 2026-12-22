package com.opendoc.scanner.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.opendoc.scanner.core.model.CompressionPreset
import com.opendoc.scanner.core.model.FilterType
import com.opendoc.scanner.core.model.PdfPageSize
import com.opendoc.scanner.core.model.ThemeMode
import com.opendoc.scanner.core.model.UserPreferences
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.openDocDataStore: DataStore<Preferences> by preferencesDataStore(name = "opendoc_prefs")

class UserPreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DEFAULT_FILTER = stringPreferencesKey("default_filter")
        val DEFAULT_PDF_SIZE = stringPreferencesKey("default_pdf_size")
        val DEFAULT_COMPRESSION = stringPreferencesKey("default_compression")
        val AUTO_CAPTURE = booleanPreferencesKey("auto_capture")
        val CAMERA_GRID = booleanPreferencesKey("camera_grid")
        val APP_LOCK = booleanPreferencesKey("app_lock")
        val APP_LOCK_PIN_HASH = stringPreferencesKey("app_lock_pin_hash")
        val PREVENT_SCREENSHOTS = booleanPreferencesKey("prevent_screenshots")
        val TRASH_RETENTION_DAYS = intPreferencesKey("trash_retention_days")
        val OCR_LANGUAGES = stringPreferencesKey("ocr_languages")
    }

    val preferencesFlow: Flow<UserPreferences> = context.openDocDataStore.data.map { prefs ->
        UserPreferences(
            themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
                ?: ThemeMode.SYSTEM,
            defaultFilter = prefs[Keys.DEFAULT_FILTER]?.let { runCatching { FilterType.valueOf(it) }.getOrNull() }
                ?: FilterType.ENHANCE,
            defaultPdfSize = prefs[Keys.DEFAULT_PDF_SIZE]?.let { runCatching { PdfPageSize.valueOf(it) }.getOrNull() }
                ?: PdfPageSize.A4,
            defaultCompression = prefs[Keys.DEFAULT_COMPRESSION]?.let {
                runCatching { CompressionPreset.valueOf(it) }.getOrNull()
            } ?: CompressionPreset.ORIGINAL,
            autoCaptureEnabled = prefs[Keys.AUTO_CAPTURE] ?: true,
            showCameraGrid = prefs[Keys.CAMERA_GRID] ?: true,
            appLockEnabled = prefs[Keys.APP_LOCK] ?: false,
            preventScreenshots = prefs[Keys.PREVENT_SCREENSHOTS] ?: false,
            trashRetentionDays = prefs[Keys.TRASH_RETENTION_DAYS] ?: 30,
            defaultOcrLanguages = prefs[Keys.OCR_LANGUAGES] ?: "eng+ind"
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.openDocDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setDefaultFilter(filter: FilterType) {
        context.openDocDataStore.edit { it[Keys.DEFAULT_FILTER] = filter.name }
    }

    suspend fun setDefaultPdfSize(size: PdfPageSize) {
        context.openDocDataStore.edit { it[Keys.DEFAULT_PDF_SIZE] = size.name }
    }

    suspend fun setDefaultCompression(preset: CompressionPreset) {
        context.openDocDataStore.edit { it[Keys.DEFAULT_COMPRESSION] = preset.name }
    }

    suspend fun setAutoCapture(enabled: Boolean) {
        context.openDocDataStore.edit { it[Keys.AUTO_CAPTURE] = enabled }
    }

    suspend fun setShowCameraGrid(enabled: Boolean) {
        context.openDocDataStore.edit { it[Keys.CAMERA_GRID] = enabled }
    }

    suspend fun setAppLock(enabled: Boolean, pinHash: String? = null) {
        context.openDocDataStore.edit {
            it[Keys.APP_LOCK] = enabled
            if (pinHash != null) it[Keys.APP_LOCK_PIN_HASH] = pinHash
        }
    }

    suspend fun getAppLockPinHash(): String? =
        context.openDocDataStore.data.first()[Keys.APP_LOCK_PIN_HASH]

    suspend fun setPreventScreenshots(enabled: Boolean) {
        context.openDocDataStore.edit { it[Keys.PREVENT_SCREENSHOTS] = enabled }
    }

    suspend fun setTrashRetentionDays(days: Int) {
        context.openDocDataStore.edit { it[Keys.TRASH_RETENTION_DAYS] = days.coerceIn(7, 365) }
    }

    suspend fun setOcrLanguages(langs: String) {
        context.openDocDataStore.edit { it[Keys.OCR_LANGUAGES] = langs }
    }
}
