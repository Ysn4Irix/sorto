package com.sorto.app.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sorto.app.core.model.OrganizationRuleConfig
import com.sorto.app.core.model.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.sortoDataStore: DataStore<Preferences> by preferencesDataStore(name = "sorto_prefs")

data class AppSettings(
    val rules: OrganizationRuleConfig = OrganizationRuleConfig(),
    val safTreeUris: Set<String> = emptySet(),
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val useDynamicColor: Boolean = true,
    val onboardingCompleted: Boolean = false,
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val groupByMonth = booleanPreferencesKey("rule_group_by_month")
        val isolateSent = booleanPreferencesKey("rule_isolate_sent")
        val archiveStatuses = booleanPreferencesKey("rule_archive_statuses")
        val flagDuplicates = booleanPreferencesKey("rule_flag_duplicates")
        val backgroundSchedule = booleanPreferencesKey("rule_background_schedule")
        val destinationFolder = stringPreferencesKey("rule_destination_folder")
        val safDestinationUri = stringPreferencesKey("rule_saf_destination_uri")
        val safTreeUris = stringSetPreferencesKey("saf_tree_uris")
        val themePreference = stringPreferencesKey("theme_preference")
        val useDynamicColor = booleanPreferencesKey("use_dynamic_color")
        val onboardingCompleted = booleanPreferencesKey("onboarding_completed")
    }

    val settingsFlow: Flow<AppSettings> = context.sortoDataStore.data.map { prefs ->
        AppSettings(
            rules = OrganizationRuleConfig(
                groupByMonth = prefs[Keys.groupByMonth] ?: true,
                isolateSent = prefs[Keys.isolateSent] ?: true,
                archiveStatuses = prefs[Keys.archiveStatuses] ?: false,
                flagDuplicates = prefs[Keys.flagDuplicates] ?: true,
                enableBackgroundSchedule = prefs[Keys.backgroundSchedule] ?: false,
                destinationFolderName = prefs[Keys.destinationFolder] ?: "Sorto",
                safDestinationTreeUri = prefs[Keys.safDestinationUri],
            ),
            safTreeUris = prefs[Keys.safTreeUris] ?: emptySet(),
            themePreference = runCatching {
                ThemePreference.valueOf(prefs[Keys.themePreference] ?: ThemePreference.SYSTEM.name)
            }.getOrDefault(ThemePreference.SYSTEM),
            useDynamicColor = prefs[Keys.useDynamicColor] ?: true,
            onboardingCompleted = prefs[Keys.onboardingCompleted] ?: false,
        )
    }

    suspend fun currentSafTreeUris(): List<String> = settingsFlow.first().safTreeUris.toList()

    suspend fun currentRules(): OrganizationRuleConfig = settingsFlow.first().rules

    suspend fun addSafTreeUri(uriString: String) {
        context.sortoDataStore.edit { prefs ->
            val current = prefs[Keys.safTreeUris] ?: emptySet()
            prefs[Keys.safTreeUris] = current + uriString
            prefs[Keys.onboardingCompleted] = true
        }
    }

    suspend fun setSafDestinationTreeUri(uriString: String?) {
        context.sortoDataStore.edit { prefs ->
            if (uriString == null) {
                prefs.remove(Keys.safDestinationUri)
            } else {
                prefs[Keys.safDestinationUri] = uriString
            }
        }
    }

    suspend fun updateRules(transform: (OrganizationRuleConfig) -> OrganizationRuleConfig) {
        context.sortoDataStore.edit { prefs ->
            val current = OrganizationRuleConfig(
                groupByMonth = prefs[Keys.groupByMonth] ?: true,
                isolateSent = prefs[Keys.isolateSent] ?: true,
                archiveStatuses = prefs[Keys.archiveStatuses] ?: false,
                flagDuplicates = prefs[Keys.flagDuplicates] ?: true,
                enableBackgroundSchedule = prefs[Keys.backgroundSchedule] ?: false,
                destinationFolderName = prefs[Keys.destinationFolder] ?: "Sorto",
                safDestinationTreeUri = prefs[Keys.safDestinationUri],
            )
            val updated = transform(current)
            prefs[Keys.groupByMonth] = updated.groupByMonth
            prefs[Keys.isolateSent] = updated.isolateSent
            prefs[Keys.archiveStatuses] = updated.archiveStatuses
            prefs[Keys.flagDuplicates] = updated.flagDuplicates
            prefs[Keys.backgroundSchedule] = updated.enableBackgroundSchedule
            prefs[Keys.destinationFolder] = updated.destinationFolderName
        }
    }

    suspend fun setThemePreference(preference: ThemePreference) {
        context.sortoDataStore.edit { prefs ->
            prefs[Keys.themePreference] = preference.name
        }
    }

    suspend fun setUseDynamicColor(enabled: Boolean) {
        context.sortoDataStore.edit { prefs ->
            prefs[Keys.useDynamicColor] = enabled
        }
    }

    suspend fun setOnboardingCompleted(completed: Boolean) {
        context.sortoDataStore.edit { prefs ->
            prefs[Keys.onboardingCompleted] = completed
        }
    }
}
