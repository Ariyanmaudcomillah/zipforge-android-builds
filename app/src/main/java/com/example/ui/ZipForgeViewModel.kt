package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.BuildArtifact
import com.example.data.model.BuildPipelineStage
import com.example.data.model.BuildVariant
import com.example.data.model.DownloadedApkResult
import com.example.data.model.GitHubRepo
import com.example.data.model.GitHubUser
import com.example.data.model.ProjectInspection
import com.example.data.model.WorkflowRun
import com.example.data.network.GitHubBuildRepository
import com.example.data.prefs.UserPreferencesRepository
import com.example.data.zip.ZipProjectParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class ZipForgeUiState(
    val isVerifyingToken: Boolean = false,
    val tokenInput: String = "",
    val savedToken: String = "",
    val connectedUser: GitHubUser? = null,
    val tokenError: String? = null,
    val repos: List<GitHubRepo> = emptyList(),
    val isLoadingRepos: Boolean = false,
    val selectedRepo: GitHubRepo? = null,
    val selectedBranch: String = "main",
    val isCreatingRepo: Boolean = false,
    val createRepoError: String? = null,
    val isInspectingZip: Boolean = false,
    val zipInspection: ProjectInspection? = null,
    val zipError: String? = null,
    val selectedVariant: BuildVariant = BuildVariant.DEBUG,
    val buildStage: BuildPipelineStage = BuildPipelineStage.Idle,
    val workflowRuns: List<WorkflowRun> = emptyList(),
    val isLoadingRuns: Boolean = false,
    val artifactsByRunId: Map<Long, List<BuildArtifact>> = emptyMap(),
    val downloadingArtifactId: Long? = null,
    val downloadedApk: DownloadedApkResult? = null,
    val snackbarMessage: String? = null
) {
    val isConnected: Boolean get() = connectedUser != null && savedToken.isNotBlank()
    val isBuilding: Boolean
        get() = buildStage is BuildPipelineStage.UploadingFiles ||
            buildStage is BuildPipelineStage.CreatingCommit ||
            buildStage is BuildPipelineStage.TriggeredWait ||
            buildStage is BuildPipelineStage.RunningInCloud
}

class ZipForgeViewModel(application: Application) : AndroidViewModel(application) {

    private val prefsRepo = UserPreferencesRepository(application.applicationContext)
    private val githubRepo = GitHubBuildRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(ZipForgeUiState())
    val uiState: StateFlow<ZipForgeUiState> = _uiState.asStateFlow()

    private var buildJob: Job? = null

    init {
        restoreSavedSession()
    }

    private fun restoreSavedSession() {
        viewModelScope.launch {
            val prefs = prefsRepo.userPrefsFlow.first()
            if (prefs.githubToken.isNotBlank()) {
                _uiState.update {
                    it.copy(
                        tokenInput = prefs.githubToken,
                        savedToken = prefs.githubToken,
                        selectedBranch = prefs.selectedBranch
                    )
                }
                verifyAndConnectInternal(
                    token = prefs.githubToken,
                    preferredOwner = prefs.selectedOwner,
                    preferredRepo = prefs.selectedRepo,
                    silent = true
                )
            }
        }
    }

    fun updateTokenInput(value: String) {
        _uiState.update { it.copy(tokenInput = value, tokenError = null) }
    }

    fun verifyAndConnect() {
        val token = _uiState.value.tokenInput.trim()
        if (token.isBlank()) {
            _uiState.update { it.copy(tokenError = "Enter a GitHub Personal Access Token first.") }
            return
        }
        viewModelScope.launch {
            verifyAndConnectInternal(
                token = token,
                preferredOwner = _uiState.value.selectedRepo?.owner?.login.orEmpty(),
                preferredRepo = _uiState.value.selectedRepo?.name.orEmpty(),
                silent = false
            )
        }
    }

    private suspend fun verifyAndConnectInternal(
        token: String,
        preferredOwner: String,
        preferredRepo: String,
        silent: Boolean
    ) {
        _uiState.update { it.copy(isVerifyingToken = true, tokenError = null) }
        val userResult = githubRepo.verifyToken(token)
        if (userResult.isFailure) {
            _uiState.update {
                it.copy(
                    isVerifyingToken = false,
                    connectedUser = null,
                    tokenError = userResult.exceptionOrNull()?.message ?: "Could not verify token."
                )
            }
            return
        }

        val user = userResult.getOrThrow()
        prefsRepo.saveToken(token)
        _uiState.update {
            it.copy(
                isVerifyingToken = false,
                savedToken = token,
                connectedUser = user,
                tokenError = null,
                snackbarMessage = if (silent) null else "Connected as @${user.login}"
            )
        }

        refreshRepositories(preferredOwner = preferredOwner, preferredRepo = preferredRepo)
    }

    fun disconnectGitHub() {
        buildJob?.cancel()
        viewModelScope.launch {
            prefsRepo.clearConnection()
            _uiState.update {
                ZipForgeUiState(
                    zipInspection = it.zipInspection,
                    selectedVariant = it.selectedVariant,
                    snackbarMessage = "Disconnected GitHub account."
                )
            }
        }
    }

    fun refreshRepositories(preferredOwner: String = "", preferredRepo: String = "") {
        val token = _uiState.value.savedToken
        if (token.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRepos = true) }
            val result = githubRepo.fetchRepositories(token)
            if (result.isSuccess) {
                val repos = result.getOrThrow()
                val current = _uiState.value.selectedRepo
                val matched = repos.firstOrNull {
                    preferredOwner.isNotBlank() &&
                        preferredRepo.isNotBlank() &&
                        it.owner.login.equals(preferredOwner, ignoreCase = true) &&
                        it.name.equals(preferredRepo, ignoreCase = true)
                } ?: repos.firstOrNull { it.id == current?.id }
                    ?: repos.firstOrNull()

                _uiState.update {
                    it.copy(
                        isLoadingRepos = false,
                        repos = repos,
                        selectedRepo = matched,
                        selectedBranch = matched?.defaultBranch ?: it.selectedBranch
                    )
                }

                if (matched != null) {
                    prefsRepo.saveSelectedRepo(matched.owner.login, matched.name, matched.defaultBranch)
                    refreshWorkflowRuns()
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingRepos = false,
                        snackbarMessage = result.exceptionOrNull()?.message
                    )
                }
            }
        }
    }

    fun selectRepository(repo: GitHubRepo) {
        viewModelScope.launch {
            prefsRepo.saveSelectedRepo(repo.owner.login, repo.name, repo.defaultBranch)
            _uiState.update {
                it.copy(
                    selectedRepo = repo,
                    selectedBranch = repo.defaultBranch,
                    workflowRuns = emptyList(),
                    artifactsByRunId = emptyMap()
                )
            }
            refreshWorkflowRuns()
        }
    }

    fun createNewRepository(name: String, isPrivate: Boolean, onSuccess: () -> Unit) {
        val token = _uiState.value.savedToken
        val trimmed = name.trim()
        if (trimmed.isBlank()) {
            _uiState.update { it.copy(createRepoError = "Repository name cannot be empty.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isCreatingRepo = true, createRepoError = null) }
            val result = githubRepo.createRepository(token, trimmed, isPrivate)
            if (result.isSuccess) {
                val created = result.getOrThrow()
                prefsRepo.saveSelectedRepo(created.owner.login, created.name, created.defaultBranch)
                _uiState.update {
                    it.copy(
                        isCreatingRepo = false,
                        repos = listOf(created) + it.repos,
                        selectedRepo = created,
                        selectedBranch = created.defaultBranch,
                        workflowRuns = emptyList(),
                        snackbarMessage = "Created repository ${created.fullName}"
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isCreatingRepo = false,
                        createRepoError = result.exceptionOrNull()?.message ?: "Failed to create repository."
                    )
                }
            }
        }
    }

    fun clearCreateRepoError() {
        _uiState.update { it.copy(createRepoError = null) }
    }

    fun inspectSelectedZip(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingZip = true,
                    zipError = null,
                    buildStage = BuildPipelineStage.Idle
                )
            }
            val result = ZipProjectParser.inspectZip(getApplication(), uri)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isInspectingZip = false,
                        zipInspection = result.getOrThrow(),
                        zipError = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isInspectingZip = false,
                        zipInspection = null,
                        zipError = result.exceptionOrNull()?.message ?: "Invalid ZIP archive."
                    )
                }
            }
        }
    }

    fun selectBuildVariant(variant: BuildVariant) {
        _uiState.update { it.copy(selectedVariant = variant) }
    }

    fun startCloudBuild() {
        val state = _uiState.value
        val token = state.savedToken
        val repo = state.selectedRepo
        val inspection = state.zipInspection

        if (!state.isConnected || repo == null) {
            _uiState.update { it.copy(snackbarMessage = "Connect GitHub and select a repository first.") }
            return
        }
        if (inspection == null) {
            _uiState.update { it.copy(snackbarMessage = "Select an exported Android project ZIP first.") }
            return
        }

        buildJob?.cancel()
        buildJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    buildStage = BuildPipelineStage.UploadingFiles(0, inspection.fileCount + 1),
                    downloadedApk = null
                )
            }

            val pushResult = githubRepo.pushProjectAndTriggerBuild(
                token = token,
                owner = repo.owner.login,
                repo = repo.name,
                branch = state.selectedBranch,
                inspection = inspection,
                variant = state.selectedVariant,
                onUploadProgress = { uploaded, total ->
                    _uiState.update {
                        it.copy(buildStage = BuildPipelineStage.UploadingFiles(uploaded, total))
                    }
                },
                onCreatingCommit = {
                    _uiState.update { it.copy(buildStage = BuildPipelineStage.CreatingCommit) }
                }
            )

            if (pushResult.isFailure) {
                _uiState.update {
                    it.copy(
                        buildStage = BuildPipelineStage.Failed(
                            pushResult.exceptionOrNull()?.message ?: "Failed to push project to GitHub."
                        )
                    )
                }
                return@launch
            }

            val commitSha = pushResult.getOrThrow()
            _uiState.update { it.copy(buildStage = BuildPipelineStage.TriggeredWait) }

            // Poll for the triggered GitHub Actions run matching our commit SHA
            var matchedRun: WorkflowRun? = null
            repeat(15) {
                delay(2500L)
                val runsResp = githubRepo.fetchWorkflowRuns(token, repo.owner.login, repo.name)
                val runs = runsResp.getOrNull().orEmpty()
                if (runs.isNotEmpty()) {
                    _uiState.update { it.copy(workflowRuns = runs) }
                }
                val found = runs.firstOrNull { it.headSha == commitSha }
                if (found != null) {
                    matchedRun = found
                    return@repeat
                }
            }

            if (matchedRun == null) {
                _uiState.update {
                    it.copy(
                        buildStage = BuildPipelineStage.Failed(
                            "Files pushed! Check the Builds tab in a few seconds if GitHub Actions is still queuing the workflow."
                        )
                    )
                }
                refreshWorkflowRuns()
                return@launch
            }

            var currentRun = matchedRun!!
            prefsRepo.saveLastBuildRunId(currentRun.id)

            // Poll until GitHub Actions finishes compiling the APK
            while (currentRun.status != "completed") {
                val detail = githubRepo.fetchWorkflowRunDetails(
                    token = token,
                    owner = repo.owner.login,
                    repo = repo.name,
                    runId = currentRun.id
                )
                if (detail.isSuccess) {
                    val (updatedRun, jobs) = detail.getOrThrow()
                    currentRun = updatedRun
                    _uiState.update {
                        it.copy(buildStage = BuildPipelineStage.RunningInCloud(updatedRun, jobs))
                    }
                    if (updatedRun.status == "completed") break
                }
                delay(5000L)
            }

            refreshWorkflowRuns()

            if (currentRun.conclusion == "success") {
                val artifacts = githubRepo.fetchRunArtifacts(
                    token = token,
                    owner = repo.owner.login,
                    repo = repo.name,
                    runId = currentRun.id
                ).getOrNull().orEmpty()

                _uiState.update {
                    it.copy(
                        buildStage = BuildPipelineStage.Succeeded(currentRun, artifacts),
                        artifactsByRunId = it.artifactsByRunId + (currentRun.id to artifacts)
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        buildStage = BuildPipelineStage.Failed(
                            message = "Cloud build ended with '${currentRun.conclusion ?: "error"}'. Open on GitHub to inspect Gradle logs.",
                            run = currentRun
                        )
                    )
                }
            }
        }
    }

    fun refreshWorkflowRuns() {
        val state = _uiState.value
        val repo = state.selectedRepo ?: return
        if (state.savedToken.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingRuns = true) }
            val result = githubRepo.fetchWorkflowRuns(state.savedToken, repo.owner.login, repo.name)
            if (result.isSuccess) {
                val runs = result.getOrThrow()
                _uiState.update { it.copy(isLoadingRuns = false, workflowRuns = runs) }
                runs.filter { it.status == "completed" && it.conclusion == "success" }
                    .take(5)
                    .forEach { run ->
                        loadArtifactsForRun(run.id)
                    }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingRuns = false,
                        snackbarMessage = result.exceptionOrNull()?.message
                    )
                }
            }
        }
    }

    fun loadArtifactsForRun(runId: Long) {
        val state = _uiState.value
        val repo = state.selectedRepo ?: return
        if (state.savedToken.isBlank()) return

        viewModelScope.launch {
            val result = githubRepo.fetchRunArtifacts(state.savedToken, repo.owner.login, repo.name, runId)
            if (result.isSuccess) {
                val list = result.getOrThrow()
                _uiState.update {
                    it.copy(artifactsByRunId = it.artifactsByRunId + (runId to list))
                }
            }
        }
    }

    fun downloadArtifactToDownloads(artifact: BuildArtifact) {
        val token = _uiState.value.savedToken
        if (token.isBlank()) return

        viewModelScope.launch {
            _uiState.update { it.copy(downloadingArtifactId = artifact.id) }
            val result = githubRepo.downloadAndExtractApk(token, artifact, saveToPublicDownloads = true)
            if (result.isSuccess) {
                val apk = result.getOrThrow()
                val msg = if (apk.downloadsUriString != null) {
                    "Saved ${apk.fileName} to Downloads/ZipForge!"
                } else {
                    "APK ready (${apk.fileName}). Use Save As or Share."
                }
                _uiState.update {
                    it.copy(
                        downloadingArtifactId = null,
                        downloadedApk = apk,
                        snackbarMessage = msg
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        downloadingArtifactId = null,
                        snackbarMessage = result.exceptionOrNull()?.message ?: "Download failed."
                    )
                }
            }
        }
    }

    fun exportApkToCustomUri(destinationUri: Uri) {
        val apk = _uiState.value.downloadedApk ?: return
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val src = File(apk.cachedPath)
                    val out = getApplication<Application>().contentResolver.openOutputStream(destinationUri)
                        ?: error("Could not open destination file.")
                    out.use { outputStream ->
                        src.inputStream().use { inputStream ->
                            inputStream.copyTo(outputStream)
                        }
                    }
                }
            }
            _uiState.update {
                it.copy(
                    snackbarMessage = if (result.isSuccess) {
                        "Exported ${apk.fileName} successfully."
                    } else {
                        "Failed to export APK: ${result.exceptionOrNull()?.message}"
                    }
                )
            }
        }
    }

    fun consumeSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }
}
