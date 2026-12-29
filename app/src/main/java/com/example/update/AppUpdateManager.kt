package com.example.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class UpdateSourceType(val label: String, val hint: String) {
    GITHUB_RELEASES(
        label = "GitHub Releases",
        hint = "Enter owner/repo (e.g. yourname/finledger) or a GitHub repo URL"
    ),
    CUSTOM_JSON(
        label = "Update JSON URL",
        hint = "HTTPS link to a JSON file with versionCode, versionName, and apkUrl"
    );

    companion object {
        fun fromRaw(raw: String?): UpdateSourceType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GITHUB_RELEASES
    }
}

data class UpdateSettings(
    val sourceType: UpdateSourceType = UpdateSourceType.GITHUB_RELEASES,
    val sourceValue: String = "",
    val autoCheckOnLaunch: Boolean = true,
    val lastCheckedAtMs: Long = 0L
)

data class AppUpdateInfo(
    val versionCode: Long?,
    val versionName: String,
    val apkUrl: String,
    val releaseNotes: String,
    val publishedLabel: String,
    val expectedSizeBytes: Long,
    val sha256Hex: String?,
    val sourceLabel: String
)

sealed interface AppUpdateUiState {
    data object Idle : AppUpdateUiState
    data object Checking : AppUpdateUiState
    data class UpToDate(val checkedVersion: String) : AppUpdateUiState
    data class UpdateAvailable(val info: AppUpdateInfo) : AppUpdateUiState
    data class Downloading(
        val info: AppUpdateInfo,
        val bytesDownloaded: Long,
        val totalBytes: Long
    ) : AppUpdateUiState {
        val progress: Float?
            get() = if (totalBytes > 0L) (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f) else null
    }
    data class ReadyToInstall(
        val info: AppUpdateInfo,
        val apkFilePath: String,
        val fileSizeBytes: Long,
        val checksumVerified: Boolean
    ) : AppUpdateUiState
    data class Error(val message: String) : AppUpdateUiState
}

object AppUpdateManager {
    private const val UPDATES_DIR = "updates"
    private const val APK_FILE_NAME = "finledger-update.apk"
    private const val TEMP_APK_FILE_NAME = "finledger-update.apk.part"
    private const val MAX_JSON_BYTES = 512 * 1024 // 512 KB
    private const val MAX_APK_BYTES = 250L * 1024L * 1024L // 250 MB hard cap
    private const val MAX_REDIRECTS = 5
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 25_000

    private val GITHUB_SLUG_SEGMENT = Regex("^[A-Za-z0-9._-]{1,100}$")
    private val SHA256_REGEX = Regex("^[a-fA-F0-9]{64}$")
    private val SHA256_IN_TEXT_REGEX = Regex("(?i)sha-?256[:=\\s]+([a-f0-9]{64})")
    private val VERSION_NUMBER_REGEX = Regex("\\d+")

    const val SAMPLE_UPDATE_JSON = """{
  "versionCode": 2,
  "versionName": "1.1.0",
  "apkUrl": "https://example.com/finledger-v1.1.0.apk",
  "releaseNotes": "Performance improvements and bug fixes.",
  "sha256": ""
}"""

    fun currentVersionName(): String = BuildConfig.VERSION_NAME
    fun currentVersionCode(): Long = BuildConfig.VERSION_CODE.toLong()

    fun getUpdatesDir(context: Context): File =
        File(context.cacheDir, UPDATES_DIR).apply { if (!exists()) mkdirs() }

    fun getCachedApkFile(context: Context): File? {
        val dir = getUpdatesDir(context)
        val file = File(dir, APK_FILE_NAME)
        return file.takeIf { it.exists() && it.isFile && it.length() > 0L && isInsideDir(it, dir) }
    }

    fun clearCachedUpdateFiles(context: Context) {
        runCatching {
            val dir = getUpdatesDir(context)
            dir.listFiles()?.forEach { child ->
                if (isInsideDir(child, dir)) child.delete()
            }
        }
    }

    fun canInstallUnknownApps(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    /**
     * Launches Android's system package installer for a verified cached APK via FileProvider.
     */
    fun launchApkInstaller(context: Context, apkFilePath: String): Result<Unit> = runCatching {
        val dir = getUpdatesDir(context)
        val apkFile = File(apkFilePath)
        require(isInsideDir(apkFile, dir)) { "Invalid update file location." }
        require(apkFile.exists() && apkFile.length() > 0L) { "Downloaded APK file is missing. Please download again." }

        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(contentUri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Parses either `owner/repo` or a `https://github.com/owner/repo...` URL into `"owner/repo"`.
     */
    fun normalizeGitHubRepo(input: String): String? {
        val trimmed = input.trim().removeSuffix("/")
        if (trimmed.isEmpty()) return null

        val slug = if (trimmed.startsWith("https://", ignoreCase = true) || trimmed.startsWith("http://", ignoreCase = true)) {
            val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
            if (!uri.scheme.equals("https", ignoreCase = true)) return null
            val host = uri.host?.lowercase(Locale.US) ?: return null
            if (host != "github.com" && host != "www.github.com") return null
            val parts = uri.path.orEmpty().trim('/').split('/').filter { it.isNotBlank() }
            if (parts.size < 2) return null
            "${parts[0]}/${parts[1].removeSuffix(".git")}"
        } else {
            val parts = trimmed.split('/').filter { it.isNotBlank() }
            if (parts.size != 2) return null
            "${parts[0]}/${parts[1].removeSuffix(".git")}"
        }

        val segments = slug.split('/')
        if (segments.size != 2) return null
        if (!GITHUB_SLUG_SEGMENT.matches(segments[0]) || !GITHUB_SLUG_SEGMENT.matches(segments[1])) return null
        return slug
    }

    fun isUpdateNewer(remote: AppUpdateInfo): Boolean {
        val currentCode = currentVersionCode()
        if (remote.versionCode != null && remote.versionCode > 0L) {
            return remote.versionCode > currentCode
        }
        return compareVersions(remote.versionName, currentVersionName()) > 0
    }

    suspend fun checkForUpdate(settings: UpdateSettings): Result<AppUpdateInfo?> = withContext(Dispatchers.IO) {
        try {
            val rawSource = settings.sourceValue.trim()
            if (rawSource.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Enter your GitHub repo or Update JSON URL first.")
                )
            }

            val info = when (settings.sourceType) {
                UpdateSourceType.GITHUB_RELEASES -> checkGitHubRelease(rawSource)
                UpdateSourceType.CUSTOM_JSON -> checkCustomJson(rawSource)
            }
            Result.success(info)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun checkGitHubRelease(rawRepo: String): AppUpdateInfo? {
        val repoSlug = normalizeGitHubRepo(rawRepo)
            ?: throw IllegalArgumentException("Enter a valid GitHub repo like username/repo.")
        val apiUrl = "https://api.github.com/repos/$repoSlug/releases/latest"
        val jsonBody = fetchTextSafely(
            rawUrl = apiUrl,
            acceptHeader = "application/vnd.github+json"
        )
        val obj = JSONObject(jsonBody)
        val tagName = obj.optString("tag_name", "").trim()
        val releaseName = obj.optString("name", "").trim()
        val body = obj.optString("body", "").trim()
        val publishedAt = obj.optString("published_at", "").trim().take(10)

        val assets = obj.optJSONArray("assets")
        var apkAsset: JSONObject? = null
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                val contentType = asset.optString("content_type", "")
                if (name.endsWith(".apk", ignoreCase = true) ||
                    contentType.equals("application/vnd.android.package-archive", ignoreCase = true)
                ) {
                    apkAsset = asset
                    break
                }
            }
        }
        if (apkAsset == null) {
            throw IllegalStateException("Latest release ($tagName) on $repoSlug does not have an .apk file attached.")
        }

        val apkUrl = apkAsset.optString("browser_download_url", "").trim()
        validateSafeHttpsUrl(apkUrl)
        val sizeBytes = apkAsset.optLong("size", 0L).coerceAtLeast(0L)
        if (sizeBytes > MAX_APK_BYTES) {
            throw IllegalStateException("Update APK is larger than the 250 MB safety limit.")
        }

        val rawDigest = apkAsset.optString("digest", "").trim()
            .removePrefix("sha256:")
            .removePrefix("SHA256:")
            .trim()
        val sha256 = rawDigest.takeIf { SHA256_REGEX.matches(it) }
            ?: SHA256_IN_TEXT_REGEX.find(body)?.groupValues?.getOrNull(1)?.lowercase(Locale.US)

        val displayVersion = tagName.ifBlank { releaseName }.ifBlank { "Latest" }
        val versionCodeHint = parseOptionalVersionCodeFromBody(body)

        return AppUpdateInfo(
            versionCode = versionCodeHint,
            versionName = displayVersion,
            apkUrl = apkUrl,
            releaseNotes = body.ifBlank { releaseName }.ifBlank { "New release available from $repoSlug." }.take(1_500),
            publishedLabel = publishedAt.ifBlank { "Latest release" },
            expectedSizeBytes = sizeBytes,
            sha256Hex = sha256,
            sourceLabel = repoSlug
        )
    }

    private suspend fun checkCustomJson(rawUrl: String): AppUpdateInfo {
        val validUrl = validateSafeHttpsUrl(rawUrl)
        val jsonBody = fetchTextSafely(rawUrl = validUrl.toString(), acceptHeader = "application/json")
        val obj = JSONObject(jsonBody)

        val versionCode = obj.optLong("versionCode", -1L).takeIf { it > 0L }
        val versionName = obj.optString("versionName", "").trim().ifBlank {
            obj.optString("version", "").trim()
        }.ifBlank {
            throw IllegalStateException("Update JSON must include versionName or versionCode.")
        }
        val apkUrl = obj.optString("apkUrl", "").trim().ifBlank {
            obj.optString("downloadUrl", "").trim()
        }.ifBlank {
            obj.optString("url", "").trim()
        }
        validateSafeHttpsUrl(apkUrl)
        if (!apkUrl.substringBefore('?').endsWith(".apk", ignoreCase = true) &&
            !apkUrl.contains(".apk", ignoreCase = true)
        ) {
            throw IllegalStateException("Update JSON apkUrl must point to an .apk file.")
        }

        val shaRaw = obj.optString("sha256", "").trim().removePrefix("sha256:").trim()
        if (shaRaw.isNotEmpty() && !SHA256_REGEX.matches(shaRaw)) {
            throw IllegalStateException("Update JSON contains an invalid SHA-256 checksum.")
        }
        val notes = obj.optString("releaseNotes", "").trim()
            .ifBlank { obj.optString("notes", "").trim() }
            .ifBlank { "A newer version of FinLedger is available." }
            .take(1_500)
        val sizeBytes = obj.optLong("sizeBytes", 0L).coerceAtLeast(0L)
        if (sizeBytes > MAX_APK_BYTES) {
            throw IllegalStateException("Update APK is larger than the 250 MB safety limit.")
        }

        return AppUpdateInfo(
            versionCode = versionCode,
            versionName = versionName,
            apkUrl = apkUrl,
            releaseNotes = notes,
            publishedLabel = obj.optString("publishedAt", "").trim().take(24).ifBlank { "Update server" },
            expectedSizeBytes = sizeBytes,
            sha256Hex = shaRaw.takeIf { it.isNotEmpty() }?.lowercase(Locale.US),
            sourceLabel = validUrl.host
        )
    }

    suspend fun downloadAndVerifyApk(
        context: Context,
        info: AppUpdateInfo,
        onProgress: (bytesDownloaded: Long, totalBytes: Long) -> Unit
    ): Result<AppUpdateUiState.ReadyToInstall> = withContext(Dispatchers.IO) {
        val dir = getUpdatesDir(context)
        val tempFile = File(dir, TEMP_APK_FILE_NAME)
        val finalFile = File(dir, APK_FILE_NAME)
        if (!isInsideDir(tempFile, dir) || !isInsideDir(finalFile, dir)) {
            return@withContext Result.failure(SecurityException("Invalid update storage path."))
        }

        var conn: HttpURLConnection? = null
        try {
            if (tempFile.exists()) tempFile.delete()
            conn = openValidatedHttpsConnection(info.apkUrl, "application/vnd.android.package-archive, application/octet-stream, */*")
            val contentLength = conn.contentLengthLong.takeIf { it > 0L } ?: info.expectedSizeBytes
            if (contentLength > MAX_APK_BYTES) {
                throw IllegalStateException("Update APK exceeds the 250 MB safety limit.")
            }

            val digest = MessageDigest.getInstance("SHA-256")
            var totalRead = 0L
            var lastReportMs = 0L

            BufferedInputStream(conn.inputStream).use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        totalRead += read
                        if (totalRead > MAX_APK_BYTES) {
                            throw IllegalStateException("Downloaded file exceeded the 250 MB safety limit.")
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)

                        val now = System.currentTimeMillis()
                        if (now - lastReportMs >= 120L) {
                            lastReportMs = now
                            onProgress(totalRead, contentLength)
                        }
                    }
                    output.flush()
                }
            }
            onProgress(totalRead, contentLength.coerceAtLeast(totalRead))

            // 1. Validate ZIP/APK magic bytes ("PK\x03\x04")
            verifyZipHeader(tempFile)

            // 2. Verify SHA-256 checksum when provided by the release or JSON manifest
            val computedSha = digest.digest().joinToString("") { "%02x".format(it) }
            val checksumVerified = if (!info.sha256Hex.isNullOrBlank()) {
                if (!computedSha.equals(info.sha256Hex, ignoreCase = true)) {
                    tempFile.delete()
                    throw SecurityException("Checksum mismatch — the downloaded APK did not match the expected SHA-256 hash.")
                }
                true
            } else {
                false
            }

            // 3. Verify package identity matches this app & prevent accidental downgrade
            val archiveInfo = readPackageArchiveInfo(context, tempFile)
                ?: run {
                    tempFile.delete()
                    throw IllegalStateException("Downloaded file is not a valid Android APK package.")
                }
            if (archiveInfo.packageName != context.packageName) {
                tempFile.delete()
                throw SecurityException("Package mismatch (${archiveInfo.packageName}). This APK is not an update for FinLedger.")
            }
            val downloadedCode = getPackageVersionCode(archiveInfo)
            if (downloadedCode < currentVersionCode()) {
                tempFile.delete()
                throw IllegalStateException("Downloaded APK (code $downloadedCode) is older than the installed version (${currentVersionCode()}).")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!tempFile.renameTo(finalFile)) {
                tempFile.copyTo(finalFile, overwrite = true)
                tempFile.delete()
            }

            Result.success(
                AppUpdateUiState.ReadyToInstall(
                    info = info.copy(
                        versionCode = downloadedCode,
                        versionName = archiveInfo.versionName ?: info.versionName
                    ),
                    apkFilePath = finalFile.absolutePath,
                    fileSizeBytes = finalFile.length(),
                    checksumVerified = checksumVerified
                )
            )
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            Result.failure(e)
        } finally {
            conn?.disconnect()
        }
    }

    private suspend fun fetchTextSafely(rawUrl: String, acceptHeader: String): String {
        val conn = openValidatedHttpsConnection(rawUrl, acceptHeader)
        return try {
            val buffer = ByteArray(8 * 1024)
            val out = java.io.ByteArrayOutputStream()
            BufferedInputStream(conn.inputStream).use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    if (out.size() + read > MAX_JSON_BYTES) {
                        throw IllegalStateException("Update response is too large.")
                    }
                    out.write(buffer, 0, read)
                }
            }
            out.toString(Charsets.UTF_8.name())
        } finally {
            conn.disconnect()
        }
    }

    private fun openValidatedHttpsConnection(initialUrl: String, acceptHeader: String): HttpURLConnection {
        var currentUrl = validateSafeHttpsUrl(initialUrl)
        repeat(MAX_REDIRECTS + 1) { hop ->
            val conn = (currentUrl.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", acceptHeader)
                setRequestProperty("User-Agent", "FinLedger-Android/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location").orEmpty().trim()
                conn.disconnect()
                if (location.isEmpty() || hop >= MAX_REDIRECTS) {
                    throw IllegalStateException("Too many redirects while contacting update server.")
                }
                val resolved = runCatching { currentUrl.toURI().resolve(location).toString() }
                    .getOrElse { throw SecurityException("Invalid redirect target from update server.") }
                currentUrl = validateSafeHttpsUrl(resolved)
            } else if (code in 200..299) {
                return conn
            } else {
                val message = when (code) {
                    404 -> "Update source or latest release not found (404)."
                    403 -> "Access denied or GitHub API rate limit reached (403)."
                    else -> "Update server returned HTTP $code."
                }
                conn.disconnect()
                throw IllegalStateException(message)
            }
        }
        throw IllegalStateException("Could not reach update server.")
    }

    /**
     * Restricts update URLs to public HTTPS endpoints and blocks loopback/private/link-local hosts.
     */
    internal fun validateSafeHttpsUrl(rawUrl: String): URL {
        val uri = runCatching { URI(rawUrl.trim()) }
            .getOrElse { throw IllegalArgumentException("Invalid update URL.") }
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            throw SecurityException("Only HTTPS update links are allowed.")
        }
        val host = uri.host?.lowercase(Locale.US)?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: throw IllegalArgumentException("Update URL is missing a hostname.")

        if (host == "localhost" || host.endsWith(".local") || host.endsWith(".internal")) {
            throw SecurityException("Local or private update hosts are not allowed.")
        }

        val addresses = runCatching { InetAddress.getAllByName(host) }.getOrNull().orEmpty()
        addresses.forEach { addr ->
            val firstOctet = addr.address.firstOrNull()?.toInt()?.and(0xFF)
            val secondOctet = addr.address.getOrNull(1)?.toInt()?.and(0xFF)
            val isPrivate10 = firstOctet == 10
            val isPrivate172 = firstOctet == 172 && secondOctet != null && secondOctet in 16..31
            val isPrivate192 = firstOctet == 192 && secondOctet == 168
            val isLinkLocalMeta = firstOctet == 169 && secondOctet == 254
            if (addr.isLoopbackAddress || addr.isAnyLocalAddress || addr.isLinkLocalAddress ||
                addr.isSiteLocalAddress || isPrivate10 || isPrivate172 || isPrivate192 || isLinkLocalMeta
            ) {
                throw SecurityException("Update URL resolved to a restricted private address.")
            }
        }
        return uri.toURL()
    }

    private fun verifyZipHeader(file: File) {
        if (file.length() < 4L) {
            file.delete()
            throw IllegalStateException("Downloaded file is empty or corrupted.")
        }
        val header = ByteArray(4)
        file.inputStream().use { input ->
            if (input.read(header) != 4) {
                file.delete()
                throw IllegalStateException("Could not verify downloaded APK file.")
            }
        }
        val isZip = header[0] == 'P'.code.toByte() &&
            header[1] == 'K'.code.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
        if (!isZip) {
            file.delete()
            throw IllegalStateException("Downloaded file is not a valid APK archive.")
        }
    }

    @Suppress("DEPRECATION")
    private fun readPackageArchiveInfo(context: Context, file: File): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(
                file.absolutePath,
                PackageManager.PackageInfoFlags.of(0L)
            )
        } else {
            context.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }

    @Suppress("DEPRECATION")
    private fun getPackageVersionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    private fun isInsideDir(file: File, baseDir: File): Boolean = runCatching {
        val basePath = baseDir.canonicalPath.trimEnd(File.separatorChar) + File.separator
        file.canonicalPath.startsWith(basePath)
    }.getOrDefault(false)

    private fun parseOptionalVersionCodeFromBody(body: String): Long? {
        val match = Regex("(?i)versionCode[:=\\s]+(\\d+)").find(body) ?: return null
        return match.groupValues.getOrNull(1)?.toLongOrNull()?.takeIf { it > 0L }
    }

    internal fun compareVersions(a: String, b: String): Int {
        val aParts = VERSION_NUMBER_REGEX.findAll(a).mapNotNull { it.value.toIntOrNull() }.toList()
        val bParts = VERSION_NUMBER_REGEX.findAll(b).mapNotNull { it.value.toIntOrNull() }.toList()
        if (aParts.isEmpty() || bParts.isEmpty()) return a.trim().compareTo(b.trim(), ignoreCase = true)
        val maxLen = maxOf(aParts.size, bParts.size)
        for (i in 0 until maxLen) {
            val av = aParts.getOrElse(i) { 0 }
            val bv = bParts.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }

    fun formatBytes(bytes: Long): String = when {
        bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
        bytes >= 1_024L -> String.format(Locale.US, "%.0f KB", bytes / 1_024.0)
        else -> "$bytes B"
    }

    fun formatLastChecked(timestampMs: Long): String {
        if (timestampMs <= 0L) return "Never checked"
        return SimpleDateFormat("dd MMM, h:mm a", Locale.US).format(Date(timestampMs))
    }
}
