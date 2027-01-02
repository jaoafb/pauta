package app.pauta.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.pauta.domain.model.ThemeMode
import app.pauta.domain.model.UserPreferences
import app.pauta.domain.repository.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException
import java.time.Instant

val Context.pautaPreferences: DataStore<Preferences> by preferencesDataStore(name = "pauta_preferences")

/**
 * Repositório DataStore de preferências locais (padrão reaproveitado do Miolo 1.0.0).
 * Armazenamento independente (`pauta_preferences`).
 */
class DataStorePreferencesRepository(
    private val dataStore: DataStore<Preferences>,
) : PreferencesRepository {

    override fun observePreferences(): Flow<UserPreferences> = dataStore.data
        .catch { error -> if (error is IOException) emit(emptyPreferences()) else throw error }
        .map { prefs -> prefs.toUserPreferences() }

    override suspend fun getPreferences(): UserPreferences = observePreferences().first()

    override suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { prefs -> prefs[THEME_MODE] = mode.name }
    }

    override suspend fun setStudySuggestionsEnabled(enabled: Boolean) {
        dataStore.edit { prefs -> prefs[STUDY_SUGGESTIONS_ENABLED] = enabled }
    }

    override suspend fun setActiveTermId(termId: Long?) {
        dataStore.edit { prefs ->
            if (termId == null) prefs.remove(ACTIVE_TERM_ID) else prefs[ACTIVE_TERM_ID] = termId
        }
    }

    override suspend fun recordBackupExport(exportedAt: Instant) {
        dataStore.edit { prefs -> prefs[LAST_BACKUP_AT] = exportedAt.toEpochMilli() }
    }

    override suspend fun setReminderFlags(
        beforeClass: Boolean?,
        beforeEvaluation: Boolean?,
        institutionalMilestones: Boolean?,
        sundayDigest: Boolean?,
    ) {
        dataStore.edit { prefs ->
            beforeClass?.let { prefs[REMIND_BEFORE_CLASS] = it }
            beforeEvaluation?.let { prefs[REMIND_BEFORE_EVALUATION] = it }
            institutionalMilestones?.let { prefs[REMIND_INSTITUTIONAL_MILESTONES] = it }
            sundayDigest?.let { prefs[REMIND_SUNDAY_DIGEST] = it }
        }
    }

    override suspend fun replacePreferences(preferences: UserPreferences) {
        dataStore.edit { prefs ->
            prefs[THEME_MODE] = preferences.themeMode.name
            prefs[STUDY_SUGGESTIONS_ENABLED] = preferences.studySuggestionsEnabled
            if (preferences.activeTermId == null) {
                prefs.remove(ACTIVE_TERM_ID)
            } else {
                prefs[ACTIVE_TERM_ID] = preferences.activeTermId
            }
            if (preferences.lastBackupAt != null) {
                prefs[LAST_BACKUP_AT] = preferences.lastBackupAt.toEpochMilli()
            }
        }
    }

    private fun Preferences.toUserPreferences(): UserPreferences {
        val theme = this[THEME_MODE]?.let { raw ->
            runCatching { ThemeMode.valueOf(raw) }.getOrNull()
        } ?: ThemeMode.SYSTEM
        return UserPreferences(
            themeMode = theme,
            studySuggestionsEnabled = this[STUDY_SUGGESTIONS_ENABLED] ?: true,
            activeTermId = this[ACTIVE_TERM_ID],
            lastBackupAt = this[LAST_BACKUP_AT]?.let(Instant::ofEpochMilli),
            remindBeforeClass = this[REMIND_BEFORE_CLASS] ?: false,
            remindBeforeEvaluation = this[REMIND_BEFORE_EVALUATION] ?: false,
            remindInstitutionalMilestones = this[REMIND_INSTITUTIONAL_MILESTONES] ?: false,
            remindSundayDigest = this[REMIND_SUNDAY_DIGEST] ?: false,
        )
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val STUDY_SUGGESTIONS_ENABLED = booleanPreferencesKey("study_suggestions_enabled")
        val ACTIVE_TERM_ID = longPreferencesKey("active_term_id")
        val LAST_BACKUP_AT = longPreferencesKey("last_backup_at_epoch_ms")
        val REMIND_BEFORE_CLASS = booleanPreferencesKey("remind_before_class")
        val REMIND_BEFORE_EVALUATION = booleanPreferencesKey("remind_before_evaluation")
        val REMIND_INSTITUTIONAL_MILESTONES = booleanPreferencesKey("remind_institutional_milestones")
        val REMIND_SUNDAY_DIGEST = booleanPreferencesKey("remind_sunday_digest")
    }
}
