package com.example.data.zip

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.data.model.ParsedProjectFile
import com.example.data.model.ProjectInspection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

object ZipProjectParser {

    private const val MAX_SINGLE_FILE_BYTES = 20L * 1024L * 1024L
    private const val MAX_TOTAL_BYTES = 90L * 1024L * 1024L

    private val ignoredPrefixes = listOf(
        ".git/",
        ".gradle/",
        ".idea/",
        "build/",
        "app/build/",
        "__MACOSX/"
    )

    private val ignoredExactFiles = setOf(
        "local.properties",
        ".DS_Store",
        "Thumbs.db"
    )

    suspend fun inspectZip(context: Context, uri: Uri): Result<ProjectInspection> =
        withContext(Dispatchers.IO) {
            runCatching {
                val archiveName = queryDisplayName(context, uri) ?: "android-project.zip"
                val rawEntries = mutableListOf<ParsedProjectFile>()
                var totalBytes = 0L

                val stream = context.contentResolver.openInputStream(uri)
                    ?: error("Could not open selected ZIP file.")

                stream.use { rawStream ->
                    ZipInputStream(BufferedInputStream(rawStream)).use { zipStream ->
                        var entry = zipStream.nextEntry
                        while (entry != null) {
                            if (!entry.isDirectory) {
                                val normalized = normalizeSafePath(entry.name)
                                if (normalized != null && !shouldSkipRaw(normalized)) {
                                    val bytes = readEntryBounded(zipStream, MAX_SINGLE_FILE_BYTES)
                                    totalBytes += bytes.size
                                    if (totalBytes > MAX_TOTAL_BYTES) {
                                        error("Project exceeds 90 MB uncompressed limit after excluding build caches.")
                                    }
                                    val isExecutable = normalized.endsWith("gradlew") || normalized.endsWith(".sh")
                                    rawEntries.add(
                                        ParsedProjectFile(
                                            relativePath = normalized,
                                            bytes = bytes,
                                            isExecutable = isExecutable
                                        )
                                    )
                                }
                            }
                            zipStream.closeEntry()
                            entry = zipStream.nextEntry
                        }
                    }
                }

                if (rawEntries.isEmpty()) {
                    error("This ZIP archive appears empty or contains no usable source files.")
                }

                val (strippedRoot, normalizedFiles) = stripCommonRootIfProject(rawEntries)
                val finalFiles = normalizedFiles.filterNot { shouldSkipNormalized(it.relativePath) }

                val hasGradleProjectMarkers = finalFiles.any { file ->
                    file.relativePath == "settings.gradle.kts" ||
                        file.relativePath == "settings.gradle" ||
                        file.relativePath == "build.gradle.kts" ||
                        file.relativePath == "build.gradle" ||
                        file.relativePath.startsWith("app/")
                }

                if (!hasGradleProjectMarkers) {
                    error("No Android Gradle files (settings.gradle.kts / build.gradle.kts / app/) found inside ZIP.")
                }

                val stringsXml = finalFiles.firstOrNull {
                    it.relativePath.endsWith("src/main/res/values/strings.xml")
                }?.bytes?.toString(Charsets.UTF_8)

                val appBuildGradle = finalFiles.firstOrNull {
                    it.relativePath == "app/build.gradle.kts" || it.relativePath == "app/build.gradle"
                }?.bytes?.toString(Charsets.UTF_8)

                val wrapperProps = finalFiles.firstOrNull {
                    it.relativePath == "gradle/wrapper/gradle-wrapper.properties"
                }?.bytes?.toString(Charsets.UTF_8)

                val hasWrapper = finalFiles.any { it.relativePath == "gradlew" } &&
                    finalFiles.any { it.relativePath == "gradle/wrapper/gradle-wrapper.jar" }

                ProjectInspection(
                    archiveName = archiveName,
                    totalSizeBytes = finalFiles.sumOf { it.bytes.size.toLong() },
                    fileCount = finalFiles.size,
                    strippedRootFolder = strippedRoot,
                    appName = extractAppName(stringsXml),
                    applicationId = extractApplicationId(appBuildGradle),
                    gradleVersion = extractGradleVersion(wrapperProps),
                    usesCompose = appBuildGradle?.contains("compose", ignoreCase = true) == true,
                    hasGradleWrapper = hasWrapper,
                    files = finalFiles
                )
            }
        }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else {
                    null
                }
            }
    }

    private fun normalizeSafePath(rawPath: String): String? {
        val cleaned = rawPath.replace('\\', '/').trimStart('/')
        if (cleaned.isBlank()) return null
        val segments = cleaned.split('/')
        if (segments.any { it == ".." || it == "." || it.isBlank() }) return null
        return segments.joinToString("/")
    }

    private fun shouldSkipRaw(path: String): Boolean {
        val fileName = path.substringAfterLast('/')
        if (fileName in ignoredExactFiles || fileName.endsWith(".iml")) return true
        return ignoredPrefixes.any { prefix ->
            path.startsWith(prefix) || path.contains("/$prefix")
        }
    }

    private fun shouldSkipNormalized(path: String): Boolean {
        val fileName = path.substringAfterLast('/')
        if (fileName in ignoredExactFiles || fileName.endsWith(".iml")) return true
        return ignoredPrefixes.any { path.startsWith(it) }
    }

    private fun stripCommonRootIfProject(
        entries: List<ParsedProjectFile>
    ): Pair<String?, List<ParsedProjectFile>> {
        val firstSegments = entries.map { it.relativePath.substringBefore('/') }.distinct()
        if (firstSegments.size == 1) {
            val candidateRoot = firstSegments.first()
            val hasNested = entries.all { it.relativePath.contains('/') }
            val strippedCheck = entries.any {
                val sub = it.relativePath.removePrefix("$candidateRoot/")
                sub == "settings.gradle.kts" ||
                    sub == "settings.gradle" ||
                    sub == "build.gradle.kts" ||
                    sub == "app/build.gradle.kts" ||
                    sub == "app/build.gradle"
            }
            if (hasNested && strippedCheck) {
                val stripped = entries.map { file ->
                    ParsedProjectFile(
                        relativePath = file.relativePath.removePrefix("$candidateRoot/"),
                        bytes = file.bytes,
                        isExecutable = file.isExecutable
                    )
                }
                return candidateRoot to stripped
            }
        }
        return null to entries
    }

    private fun readEntryBounded(zipStream: ZipInputStream, maxBytes: Long): ByteArray {
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var count: Int
        var total = 0L
        while (zipStream.read(buffer).also { count = it } != -1) {
            total += count
            if (total > maxBytes) {
                error("A single file in the ZIP exceeds the 20 MB limit.")
            }
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }

    private fun extractAppName(stringsXml: String?): String? {
        if (stringsXml == null) return null
        val regex = Regex("""<string\s+name="app_name"\s*>([^<]+)</string>""")
        return regex.find(stringsXml)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractApplicationId(gradleText: String?): String? {
        if (gradleText == null) return null
        val regex = Regex("""applicationId\s*=?\s*["']([^"']+)["']""")
        return regex.find(gradleText)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun extractGradleVersion(wrapperProps: String?): String? {
        if (wrapperProps == null) return null
        val regex = Regex("""gradle-([0-9]+\.[0-9]+(?:\.[0-9]+)?)-""")
        return regex.find(wrapperProps)?.groupValues?.getOrNull(1)?.trim()
    }
}
