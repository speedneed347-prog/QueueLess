package com.example.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.common.AppLanguage
import com.example.core.common.ThemePreference
import com.example.domain.model.AppRole
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.queueLessDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "queueless_user_prefs"
)

data class LocalAppPreferences(
    val onboardingCompleted: Boolean = false,
    val language: AppLanguage = AppLanguage.ENGLISH,
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val dynamicColor: Boolean = false,
    val activeWorkspace: AppRole = AppRole.CUSTOMER,
    val businessDraftJson: String? = null
)

class UserPreferencesRepository(context: Context) {
    private val dataStore = context.applicationContext.queueLessDataStore

    val preferencesFlow: Flow<LocalAppPreferences> = dataStore.data.map { prefs ->
        LocalAppPreferences(
            onboardingCompleted = prefs[KEY_ONBOARDING_COMPLETED] ?: false,
            language = AppLanguage.fromCode(prefs[KEY_LANGUAGE]),
            themePreference = ThemePreference.fromCode(prefs[KEY_THEME]),
            dynamicColor = prefs[KEY_DYNAMIC_COLOR] ?: false,
            activeWorkspace = AppRole.fromRaw(prefs[KEY_WORKSPACE]),
            businessDraftJson = prefs[KEY_BUSINESS_DRAFT_JSON]
        )
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        dataStore.edit { it[KEY_ONBOARDING_COMPLETED] = completed }
    }

    suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { it[KEY_LANGUAGE] = language.code }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        dataStore.edit { it[KEY_THEME] = preference.code }
    }

    suspend fun setDynamicColor(enabled: Boolean) {
        dataStore.edit { it[KEY_DYNAMIC_COLOR] = enabled }
    }

    suspend fun setActiveWorkspace(role: AppRole) {
        dataStore.edit { it[KEY_WORKSPACE] = role.name }
    }

    suspend fun resetWorkspaceToCustomer() {
        dataStore.edit { it[KEY_WORKSPACE] = AppRole.CUSTOMER.name }
    }

    suspend fun saveBusinessOnboardingDraft(draftJson: String) {
        dataStore.edit { it[KEY_BUSINESS_DRAFT_JSON] = draftJson }
    }

    suspend fun clearBusinessOnboardingDraft() {
        dataStore.edit { it.remove(KEY_BUSINESS_DRAFT_JSON) }
    }

    private companion object {
        val KEY_ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val KEY_LANGUAGE = stringPreferencesKey("language_code")
        val KEY_THEME = stringPreferencesKey("theme_preference")
        val KEY_DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val KEY_WORKSPACE = stringPreferencesKey("active_workspace")
        val KEY_BUSINESS_DRAFT_JSON = stringPreferencesKey("business_onboarding_draft_json")
    }
}
