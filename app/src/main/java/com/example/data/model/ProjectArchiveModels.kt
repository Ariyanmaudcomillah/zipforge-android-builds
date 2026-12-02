package com.example.data.model

enum class BuildVariant(val label: String, val gradleTask: String, val apkSubdir: String) {
    DEBUG("Debug APK", "assembleDebug", "debug"),
    RELEASE("Release (Unsigned) APK", "assembleRelease", "release")
}

class ParsedProjectFile(
    val relativePath: String,
    val bytes: ByteArray,
    val isExecutable: Boolean = false
)

data class ProjectInspection(
    val archiveName: String,
    val totalSizeBytes: Long,
    val fileCount: Int,
    val strippedRootFolder: String?,
    val appName: String?,
    val applicationId: String?,
    val gradleVersion: String?,
    val usesCompose: Boolean,
    val hasGradleWrapper: Boolean,
    val files: List<ParsedProjectFile>
)

sealed interface BuildPipelineStage {
    data object Idle : BuildPipelineStage
    data class UploadingFiles(val uploaded: Int, val total: Int) : BuildPipelineStage
    data object CreatingCommit : BuildPipelineStage
    data object TriggeredWait : BuildPipelineStage
    data class RunningInCloud(val run: WorkflowRun, val jobs: List<WorkflowJob>) : BuildPipelineStage
    data class Succeeded(val run: WorkflowRun, val artifacts: List<BuildArtifact>) : BuildPipelineStage
    data class Failed(val message: String, val run: WorkflowRun? = null) : BuildPipelineStage
}

data class DownloadedApkResult(
    val fileName: String,
    val sizeBytes: Long,
    val cachedPath: String,
    val downloadsUriString: String?
)
