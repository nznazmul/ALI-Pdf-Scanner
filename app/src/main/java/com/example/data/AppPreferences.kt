package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.aliPdfDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ali_pdf_preferences"
)

enum class SortField { NAME, DATE, SIZE }

enum class ReaderScrollMode { VERTICAL, HORIZONTAL }

data class UserPrefs(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val sortField: SortField = SortField.DATE,
    val sortAscending: Boolean = false,
    val defaultScrollMode: ReaderScrollMode = ReaderScrollMode.VERTICAL,
    val readerNightMode: Boolean = false,
    val hasShownStorageRationale: Boolean = false,
    val hasCompletedOnboarding: Boolean = false,
    val pdfCloseCount: Int = 0
)

class AppPreferences(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SORT_FIELD = stringPreferencesKey("sort_field")
        val SORT_ASCENDING = booleanPreferencesKey("sort_ascending")
        val SCROLL_MODE = stringPreferencesKey("scroll_mode")
        val READER_NIGHT_MODE = booleanPreferencesKey("reader_night_mode")
        val STORAGE_RATIONALE_SHOWN = booleanPreferencesKey("storage_rationale_shown")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val PDF_CLOSE_COUNT = intPreferencesKey("pdf_close_count")
    }

    val prefsFlow: Flow<UserPrefs> = context.aliPdfDataStore.data.map { prefs ->
        UserPrefs(
            themeMode = prefs[Keys.THEME_MODE]?.let {
                runCatching { AppThemeMode.valueOf(it) }.getOrNull()
            } ?: AppThemeMode.SYSTEM,
            sortField = prefs[Keys.SORT_FIELD]?.let {
                runCatching { SortField.valueOf(it) }.getOrNull()
            } ?: SortField.DATE,
            sortAscending = prefs[Keys.SORT_ASCENDING] ?: false,
            defaultScrollMode = prefs[Keys.SCROLL_MODE]?.let {
                runCatching { ReaderScrollMode.valueOf(it) }.getOrNull()
            } ?: ReaderScrollMode.VERTICAL,
            readerNightMode = prefs[Keys.READER_NIGHT_MODE] ?: false,
            hasShownStorageRationale = prefs[Keys.STORAGE_RATIONALE_SHOWN] ?: false,
            hasCompletedOnboarding = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            pdfCloseCount = prefs[Keys.PDF_CLOSE_COUNT] ?: 0
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.aliPdfDataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setSort(field: SortField, ascending: Boolean) {
        context.aliPdfDataStore.edit {
            it[Keys.SORT_FIELD] = field.name
            it[Keys.SORT_ASCENDING] = ascending
        }
    }

    suspend fun setDefaultScrollMode(mode: ReaderScrollMode) {
        context.aliPdfDataStore.edit { it[Keys.SCROLL_MODE] = mode.name }
    }

    suspend fun setReaderNightMode(enabled: Boolean) {
        context.aliPdfDataStore.edit { it[Keys.READER_NIGHT_MODE] = enabled }
    }

    suspend fun markStorageRationaleShown() {
        context.aliPdfDataStore.edit { it[Keys.STORAGE_RATIONALE_SHOWN] = true }
    }

    suspend fun markOnboardingCompleted() {
        context.aliPdfDataStore.edit { it[Keys.ONBOARDING_COMPLETED] = true }
    }

    suspend fun incrementPdfCloseCount(): Int {
        var newCount = 0
        context.aliPdfDataStore.edit { prefs ->
            newCount = (prefs[Keys.PDF_CLOSE_COUNT] ?: 0) + 1
            prefs[Keys.PDF_CLOSE_COUNT] = newCount
        }
        return newCount
    }

    suspend fun snapshot(): UserPrefs = prefsFlow.first()
}
