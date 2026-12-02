package com.example.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "zipforge_prefs")

data class UserPrefs(
    val githubToken: String = "",
    val selectedOwner: String = "",
    val selectedRepo: String = "",
    val selectedBranch: String = "main",
    val lastBuildRunId: Long? = null
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val GITHUB_TOKEN = stringPreferencesKey("github_token")
        val SELECTED_OWNER = stringPreferencesKey("selected_owner")
        val SELECTED_REPO = stringPreferencesKey("selected_repo")
        val SELECTED_BRANCH = stringPreferencesKey("selected_branch")
        val LAST_BUILD_RUN_ID = longPreferencesKey("last_build_run_id")
    }

    val userPrefsFlow: Flow<UserPrefs> = context.dataStore.data.map { prefs ->
        UserPrefs(
            githubToken = prefs[Keys.GITHUB_TOKEN].orEmpty(),
            selectedOwner = prefs[Keys.SELECTED_OWNER].orEmpty(),
            selectedRepo = prefs[Keys.SELECTED_REPO].orEmpty(),
            selectedBranch = prefs[Keys.SELECTED_BRANCH] ?: "main",
            lastBuildRunId = prefs[Keys.LAST_BUILD_RUN_ID]
        )
    }

    suspend fun saveToken(token: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.GITHUB_TOKEN] = token.trim()
        }
    }

    suspend fun clearConnection() {
        context.dataStore.edit { prefs ->
            prefs.remove(Keys.GITHUB_TOKEN)
            prefs.remove(Keys.SELECTED_OWNER)
            prefs.remove(Keys.SELECTED_REPO)
            prefs.remove(Keys.SELECTED_BRANCH)
            prefs.remove(Keys.LAST_BUILD_RUN_ID)
        }
    }

    suspend fun saveSelectedRepo(owner: String, repo: String, branch: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_OWNER] = owner
            prefs[Keys.SELECTED_REPO] = repo
            prefs[Keys.SELECTED_BRANCH] = branch.ifBlank { "main" }
        }
    }

    suspend fun saveLastBuildRunId(runId: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_BUILD_RUN_ID] = runId
        }
    }
}
