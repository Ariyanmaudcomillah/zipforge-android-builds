package com.example.data.network

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Base64
import com.example.data.model.BootstrapFileRequest
import com.example.data.model.BuildArtifact
import com.example.data.model.BuildVariant
import com.example.data.model.CreateBlobRequest
import com.example.data.model.CreateCommitRequest
import com.example.data.model.CreateRefRequest
import com.example.data.model.CreateRepoRequest
import com.example.data.model.CreateTreeRequest
import com.example.data.model.DownloadedApkResult
import com.example.data.model.GitHubRepo
import com.example.data.model.GitHubUser
import com.example.data.model.GitTreeEntry
import com.example.data.model.ParsedProjectFile
import com.example.data.model.ProjectInspection
import com.example.data.model.UpdateRefRequest
import com.example.data.model.WorkflowJob
import com.example.data.model.WorkflowRun
import com.example.data.zip.WorkflowGenerator
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipInputStream

class GitHubBuildRepository(private val context: Context) {

    private val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(90, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val request = chain.request().newBuilder()
                .header("Accept", "application/vnd.github+json")
                .header("X-GitHub-Api-Version", "2022-11-28")
                .build()
            chain.proceed(request)
        }
        .build()

    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val api: GitHubApiService = Retrofit.Builder()
        .baseUrl("https://api.github.com/")
        .client(okHttpClient)
        .addConverterFactory(MoshiConverterFactory.create(moshi))
        .build()
        .create(GitHubApiService::class.java)

    private fun authHeader(token: String): String = "Bearer ${token.trim()}"

    suspend fun verifyToken(token: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        runCatching {
            api.getCurrentUser(authHeader(token))
        }.mapFailure()
    }

    suspend fun fetchRepositories(token: String): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        runCatching {
            api.listUserRepos(authHeader(token))
        }.mapFailure()
    }

    suspend fun createRepository(
        token: String,
        name: String,
        isPrivate: Boolean
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        runCatching {
            api.createRepo(
                auth = authHeader(token),
                body = CreateRepoRequest(
                    name = name.trim(),
                    private = isPrivate,
                    autoInit = true
                )
            )
        }.mapFailure()
    }

    suspend fun pushProjectAndTriggerBuild(
        token: String,
        owner: String,
        repo: String,
        branch: String,
        inspection: ProjectInspection,
        variant: BuildVariant,
        onUploadProgress: (uploaded: Int, total: Int) -> Unit,
        onCreatingCommit: () -> Unit
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val auth = authHeader(token)
            val safeBranch = branch.ifBlank { "main" }

            // 1. Ensure repository has at least one commit/branch before Git Data API calls
            var headCommitSha: String? = null
            val refResp = api.getBranchRef(auth, owner, repo, safeBranch)
            if (refResp.isSuccessful) {
                headCommitSha = refResp.body()?.obj?.sha
            } else if (refResp.code() == 404 || refResp.code() == 409) {
                val readmeContent = Base64.encodeToString(
                    "# $repo\nInitialized by ZipForge\n".toByteArray(),
                    Base64.NO_WRAP
                )
                val bootstrap = api.putFileContent(
                    auth = auth,
                    owner = owner,
                    repo = repo,
                    path = "README.md",
                    body = BootstrapFileRequest(
                        message = "Initialize repository for ZipForge",
                        content = readmeContent,
                        branch = safeBranch
                    )
                )
                if (!bootstrap.isSuccessful && bootstrap.code() != 422) {
                    error("Failed to initialize repository branch '$safeBranch' (HTTP ${bootstrap.code()}).")
                }
                val retryRef = api.getBranchRef(auth, owner, repo, safeBranch)
                headCommitSha = retryRef.body()?.obj?.sha
            } else {
                error("Could not access branch '$safeBranch' (HTTP ${refResp.code()}).")
            }

            // 2. Prepare project files + generated GitHub Actions workflow YAML
            val workflowBytes = WorkflowGenerator.generateWorkflowYaml(safeBranch, variant)
                .toByteArray(Charsets.UTF_8)

            val allFiles = inspection.files
                .filterNot { it.relativePath == WorkflowGenerator.WORKFLOW_PATH } +
                ParsedProjectFile(
                    relativePath = WorkflowGenerator.WORKFLOW_PATH,
                    bytes = workflowBytes,
                    isExecutable = false
                )

            val total = allFiles.size
            val counter = AtomicInteger(0)
            onUploadProgress(0, total)

            // 3. Upload all file blobs with bounded parallelism
            val semaphore = Semaphore(5)
            val treeEntries = coroutineScope {
                allFiles.map { file ->
                    async {
                        semaphore.withPermit {
                            val b64 = Base64.encodeToString(file.bytes, Base64.NO_WRAP)
                            val blob = api.createBlob(
                                auth = auth,
                                owner = owner,
                                repo = repo,
                                body = CreateBlobRequest(content = b64, encoding = "base64")
                            )
                            val done = counter.incrementAndGet()
                            onUploadProgress(done, total)
                            GitTreeEntry(
                                path = file.relativePath,
                                mode = if (file.isExecutable) "100755" else "100644",
                                type = "blob",
                                sha = blob.sha
                            )
                        }
                    }
                }.awaitAll()
            }

            // 4. Create Git tree, commit, and update branch reference
            onCreatingCommit()
            val treeResponse = api.createTree(
                auth = auth,
                owner = owner,
                repo = repo,
                body = CreateTreeRequest(
                    tree = treeEntries,
                    baseTree = null
                )
            )

            val parents = if (headCommitSha != null) listOf(headCommitSha) else emptyList()
            val commitMsg = "ZipForge build: ${inspection.appName ?: inspection.archiveName} (${variant.gradleTask})"
            val commitResponse = api.createCommit(
                auth = auth,
                owner = owner,
                repo = repo,
                body = CreateCommitRequest(
                    message = commitMsg,
                    tree = treeResponse.sha,
                    parents = parents
                )
            )

            if (headCommitSha != null) {
                api.updateBranchRef(
                    auth = auth,
                    owner = owner,
                    repo = repo,
                    branch = safeBranch,
                    body = UpdateRefRequest(sha = commitResponse.sha, force = true)
                )
            } else {
                api.createBranchRef(
                    auth = auth,
                    owner = owner,
                    repo = repo,
                    body = CreateRefRequest(ref = "refs/heads/$safeBranch", sha = commitResponse.sha)
                )
            }

            commitResponse.sha
        }.mapFailure()
    }

    suspend fun fetchWorkflowRuns(
        token: String,
        owner: String,
        repo: String
    ): Result<List<WorkflowRun>> = withContext(Dispatchers.IO) {
        runCatching {
            api.getWorkflowRuns(authHeader(token), owner, repo).workflowRuns
        }.mapFailure()
    }

    suspend fun fetchWorkflowRunDetails(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): Result<Pair<WorkflowRun, List<WorkflowJob>>> = withContext(Dispatchers.IO) {
        runCatching {
            val auth = authHeader(token)
            val run = api.getWorkflowRun(auth, owner, repo, runId)
            val jobs = api.getWorkflowJobs(auth, owner, repo, runId).jobs
            run to jobs
        }.mapFailure()
    }

    suspend fun fetchRunArtifacts(
        token: String,
        owner: String,
        repo: String,
        runId: Long
    ): Result<List<BuildArtifact>> = withContext(Dispatchers.IO) {
        runCatching {
            api.getRunArtifacts(authHeader(token), owner, repo, runId).artifacts
                .filterNot { it.expired }
        }.mapFailure()
    }

    suspend fun downloadAndExtractApk(
        token: String,
        artifact: BuildArtifact,
        saveToPublicDownloads: Boolean = true
    ): Result<DownloadedApkResult> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url(artifact.archiveDownloadUrl)
                .header("Authorization", authHeader(token))
                .header("Accept", "application/vnd.github+json")
                .build()

            val exportDir = File(context.cacheDir, "apk_exports").apply { mkdirs() }
            var extractedFile: File? = null
            var extractedName = "app-debug.apk"

            okHttpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    error("Artifact download failed (HTTP ${response.code}).")
                }
                val bodyStream = response.body?.byteStream()
                    ?: error("Empty artifact response body.")

                ZipInputStream(BufferedInputStream(bodyStream)).use { zipStream ->
                    var entry = zipStream.nextEntry
                    while (entry != null) {
                        val safeName = entry.name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
                        if (!entry.isDirectory && safeName.endsWith(".apk", ignoreCase = true)) {
                            extractedName = safeName
                            val outFile = File(exportDir, safeName)
                            FileOutputStream(outFile).use { fos ->
                                zipStream.copyTo(fos)
                            }
                            extractedFile = outFile
                            break
                        }
                        zipStream.closeEntry()
                        entry = zipStream.nextEntry
                    }
                }
            }

            val apkFile = extractedFile ?: error("No .apk file found inside the GitHub build artifact.")
            val downloadsUri = if (saveToPublicDownloads) {
                copyApkToDownloads(apkFile, extractedName)
            } else {
                null
            }

            DownloadedApkResult(
                fileName = extractedName,
                sizeBytes = apkFile.length(),
                cachedPath = apkFile.absolutePath,
                downloadsUriString = downloadsUri
            )
        }.mapFailure()
    }

    private fun copyApkToDownloads(apkFile: File, fileName: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, fileName)
            put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
            put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/ZipForge")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val resolver = context.contentResolver
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return null
        resolver.openOutputStream(uri)?.use { out ->
            apkFile.inputStream().use { input ->
                input.copyTo(out)
            }
        }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return uri.toString()
    }

    private fun <T> Result<T>.mapFailure(): Result<T> {
        val err = exceptionOrNull() ?: return this
        val friendly = when (err) {
            is HttpException -> when (err.code()) {
                401 -> "GitHub rejected your token (401 Unauthorized). Please verify your token in the GitHub tab."
                403 -> "Permission denied or rate-limited (403). Ensure your token has 'repo' and 'workflow' permissions."
                404 -> "Repository or endpoint not found (404). Check the repository name and token access."
                422 -> "GitHub could not process this request (422). The repository name may already exist."
                else -> "GitHub API error (HTTP ${err.code()}): ${err.message()}"
            }
            else -> err.message ?: "Unexpected network or file error."
        }
        return Result.failure(IllegalStateException(friendly, err))
    }
}
