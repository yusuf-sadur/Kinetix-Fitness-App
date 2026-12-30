package com.kinetix.pulse.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.kinetix.pulse.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val notes: String,
    val apkDownloadUrl: String,
    val apkName: String,
    val htmlUrl: String = ""
)

sealed interface UpdateCheckResult {
    data object UpToDate : UpdateCheckResult
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

/**
 * Checks GitHub Releases for the strictly highest published semantic version of YSK Fitness,
 * streams the mobile release APK with live progress, and launches the system package installer
 * via FileProvider (matching Prayer Companion's OTA update flow).
 */
object AppUpdateChecker {
    private val json = Json { ignoreUnknownKeys = true }
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    suspend fun checkForUpdate(repo: String = BuildConfig.GITHUB_REPO): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            if (repo.isBlank() || repo.startsWith("OWNER/")) {
                return@withContext UpdateCheckResult.Error("GitHub repository not configured yet.")
            }
            var conn: HttpURLConnection? = null
            try {
                val url = URL("https://api.github.com/repos/$repo/releases?per_page=20")
                conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = true
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "YSKFitness/${BuildConfig.VERSION_NAME}")
                }
                val code = conn.responseCode
                if (code == 404) {
                    return@withContext UpdateCheckResult.UpToDate
                }
                if (code !in 200..299) {
                    return@withContext UpdateCheckResult.Error("Could not reach GitHub (HTTP $code)")
                }
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                if (body.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Empty response from GitHub")
                }

                val allReleases = json.parseToJsonElement(body).jsonArray
                val candidates = allReleases.mapNotNull { elem ->
                    val obj = elem.jsonObject
                    val isDraft = obj["draft"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                    val isPre = obj["prerelease"]?.jsonPrimitive?.content?.toBooleanStrictOrNull() ?: false
                    if (isDraft || isPre) return@mapNotNull null

                    val rawTag = obj["tag_name"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val remoteVersion = rawTag.removePrefix("v").removePrefix("V").trim()
                    val notes = obj["body"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val htmlUrl = obj["html_url"]?.jsonPrimitive?.content?.trim().orEmpty()
                    val assets = obj["assets"]?.jsonArray.orEmpty()
                    val phoneApkAsset = assets
                        .map { it.jsonObject }
                        .firstOrNull { asset ->
                            val name = asset["name"]?.jsonPrimitive?.content.orEmpty().lowercase()
                            name.endsWith(".apk") && !name.contains("wear")
                        } ?: return@mapNotNull null

                    val downloadUrl = phoneApkAsset["browser_download_url"]?.jsonPrimitive?.content
                        ?: return@mapNotNull null
                    val apkName = phoneApkAsset["name"]?.jsonPrimitive?.content ?: "ysk-fitness-mobile.apk"
                    ReleaseInfo(
                        versionName = remoteVersion,
                        notes = notes,
                        apkDownloadUrl = downloadUrl,
                        apkName = apkName,
                        htmlUrl = htmlUrl
                    )
                }

                // Always pick the strictly highest semantic version among published releases
                val newest = candidates.maxWithOrNull { a, b ->
                    compareSemver(a.versionName, b.versionName)
                } ?: return@withContext UpdateCheckResult.UpToDate

                if (compareSemver(newest.versionName, BuildConfig.VERSION_NAME) > 0) {
                    UpdateCheckResult.UpdateAvailable(newest)
                } else {
                    UpdateCheckResult.UpToDate
                }
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.message ?: "Could not check for updates")
            } finally {
                conn?.disconnect()
            }
        }

    suspend fun downloadAndInstall(
        context: Context,
        release: ReleaseInfo,
        onProgress: (Int) -> Unit = {}
    ): Result<Boolean> = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val outFile = File(updatesDir, release.apkName)

            val conn = openFollowingRedirects(release.apkDownloadUrl)
            try {
                val code = conn.responseCode
                if (code !in 200..299) {
                    throw IOException("Download failed (HTTP $code)")
                }
                val total = conn.contentLengthLong
                var downloaded = 0L
                conn.inputStream.use { input ->
                    outFile.outputStream().use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read == -1) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                onProgress(((downloaded * 100L) / total).toInt().coerceIn(0, 100))
                            }
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }

            val installed = withContext(Dispatchers.Main) {
                launchInstaller(context, outFile)
            }
            Result.success(installed)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun openFollowingRedirects(initialUrl: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "YSKFitness/${BuildConfig.VERSION_NAME}")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect without Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while downloading update")
    }

    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun openInstallPermissionSettings(context: Context) {
        val settingsIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(settingsIntent)
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean {
        if (!canInstallPackages(context)) {
            openInstallPermissionSettings(context)
            return false
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
        return true
    }

    internal fun compareSemver(a: String, b: String): Int {
        val partsA = a.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val partsB = b.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
