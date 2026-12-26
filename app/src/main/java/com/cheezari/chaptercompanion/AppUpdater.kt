package com.cheezari.chaptercompanion

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

const val GITHUB_RELEASES_API_URL =
    "https://api.github.com/repos/cheezari/ABCD-audiobook-companion/releases?per_page=20"
private const val APK_UPDATES_DIR = "apk_updates"
private const val MAX_APK_BYTES = 250L * 1024L * 1024L
private val VERSION_CODE_REGEX = Regex("-vc(\\d+)\\.apk$", RegexOption.IGNORE_CASE)

data class ReleaseCandidate(
    val tagName: String,
    val name: String,
    val body: String,
    val isPrerelease: Boolean,
    val isDraft: Boolean,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val publishedAt: String
)

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Int?,
    val isPrerelease: Boolean,
    val releaseNotes: String,
    val apkAssetName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpToDate(
        val currentVersionName: String,
        val currentVersionCode: Int
    ) : UpdateCheckResult

    data class UpdateAvailable(
        val update: AppUpdateInfo
    ) : UpdateCheckResult
}

fun normalizeVersionName(raw: String): String {
    val trimmed = raw.trim()
    val withoutV = if (trimmed.startsWith("v", ignoreCase = true)) {
        trimmed.substring(1)
    } else {
        trimmed
    }
    return withoutV.removeSuffix("-debug")
}

fun extractVersionCodeFromAssetName(assetName: String): Int? {
    val match = VERSION_CODE_REGEX.find(assetName.trim()) ?: return null
    return match.groupValues.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 }
}

fun compareVersionNames(remote: String, current: String): Int {
    val normRemote = normalizeVersionName(remote)
    val normCurrent = normalizeVersionName(current)

    val remoteCore = normRemote.substringBefore('-')
    val currentCore = normCurrent.substringBefore('-')

    val remoteParts = remoteCore.split('.').map { it.toIntOrNull() ?: 0 }
    val currentParts = currentCore.split('.').map { it.toIntOrNull() ?: 0 }
    val maxLen = maxOf(remoteParts.size, currentParts.size)

    for (i in 0 until maxLen) {
        val r = remoteParts.getOrElse(i) { 0 }
        val c = currentParts.getOrElse(i) { 0 }
        if (r != c) return r.compareTo(c)
    }

    val remotePre = normRemote.substringAfter('-', "")
    val currentPre = normCurrent.substringAfter('-', "")
    if (remotePre == currentPre) return 0
    if (remotePre.isEmpty()) return 1
    if (currentPre.isEmpty()) return -1

    val remoteTokens = remotePre.split('.')
    val currentTokens = currentPre.split('.')
    val maxPreLen = maxOf(remoteTokens.size, currentTokens.size)
    for (i in 0 until maxPreLen) {
        val rt = remoteTokens.getOrNull(i) ?: return -1
        val ct = currentTokens.getOrNull(i) ?: return 1
        val ri = rt.toIntOrNull()
        val ci = ct.toIntOrNull()
        val cmp = if (ri != null && ci != null) ri.compareTo(ci) else rt.compareTo(ct)
        if (cmp != 0) return cmp
    }
    return 0
}

fun isReleaseNewer(
    remoteVersionName: String,
    remoteVersionCode: Int?,
    currentVersionName: String,
    currentVersionCode: Int
): Boolean {
    return if (remoteVersionCode != null) {
        remoteVersionCode > currentVersionCode
    } else {
        compareVersionNames(remoteVersionName, currentVersionName) > 0
    }
}

fun selectBestRelease(
    candidates: List<ReleaseCandidate>,
    currentVersionName: String,
    currentVersionCode: Int,
    includeBeta: Boolean
): UpdateCheckResult {
    val eligible = candidates.filter { candidate ->
        !candidate.isDraft &&
            candidate.apkDownloadUrl.startsWith("https://") &&
            candidate.apkAssetName.endsWith(".apk", ignoreCase = true) &&
            (includeBeta || !candidate.isPrerelease)
    }
    if (eligible.isEmpty()) {
        return UpdateCheckResult.UpToDate(currentVersionName, currentVersionCode)
    }

    val best = eligible.maxWithOrNull { a, b ->
        val vcA = extractVersionCodeFromAssetName(a.apkAssetName)
        val vcB = extractVersionCodeFromAssetName(b.apkAssetName)
        if (vcA != null && vcB != null && vcA != vcB) {
            vcA.compareTo(vcB)
        } else {
            compareVersionNames(a.tagName.ifBlank { a.name }, b.tagName.ifBlank { b.name })
        }
    } ?: return UpdateCheckResult.UpToDate(currentVersionName, currentVersionCode)

    val bestVersionCode = extractVersionCodeFromAssetName(best.apkAssetName)
    val bestVersionName = normalizeVersionName(best.tagName.ifBlank { best.name })

    return if (isReleaseNewer(bestVersionName, bestVersionCode, currentVersionName, currentVersionCode)) {
        UpdateCheckResult.UpdateAvailable(
            AppUpdateInfo(
                tagName = best.tagName,
                versionName = bestVersionName,
                versionCode = bestVersionCode,
                isPrerelease = best.isPrerelease,
                releaseNotes = best.body.trim(),
                apkAssetName = best.apkAssetName,
                apkDownloadUrl = best.apkDownloadUrl,
                apkSizeBytes = best.apkSizeBytes
            )
        )
    } else {
        UpdateCheckResult.UpToDate(currentVersionName, currentVersionCode)
    }
}

fun formatApkSizeMb(bytes: Long): String {
    if (bytes <= 0L) return ""
    return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private val baseUpdaterHttpClient: OkHttpClient by lazy { OkHttpClient() }

suspend fun checkForAppUpdate(
    currentVersionName: String,
    currentVersionCode: Int,
    includeBeta: Boolean
): UpdateCheckResult = withContext(Dispatchers.IO) {
    val client = baseUpdaterHttpClient.newBuilder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    // format: GitHub REST API requires a User-Agent header on every request
    val request = Request.Builder()
        .url(GITHUB_RELEASES_API_URL)
        .header("Accept", "application/vnd.github+json")
        .header("User-Agent", "ABCD-Android")
        .get()
        .build()

    client.newCall(request).execute().use { response ->
        if (response.code == 404) {
            return@withContext UpdateCheckResult.UpToDate(currentVersionName, currentVersionCode)
        }
        if (response.code == 403) {
            throw RuntimeException("GitHub rate limit reached. Try again later.")
        }
        if (!response.isSuccessful) {
            throw RuntimeException("GitHub returned HTTP ${response.code}.")
        }

        val body = response.body?.string().orEmpty()
        val array = JSONArray(body)
        val candidates = buildList {
            for (i in 0 until array.length()) {
                val rel = array.optJSONObject(i) ?: continue
                val assets = rel.optJSONArray("assets") ?: continue
                var apkName = ""
                var apkUrl = ""
                var apkSize = 0L
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val name = asset.optString("name", "")
                    val url = asset.optString("browser_download_url", "")
                    if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                        apkName = name
                        apkUrl = url
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
                if (apkUrl.isNotBlank()) {
                    add(
                        ReleaseCandidate(
                            tagName = rel.optString("tag_name", ""),
                            name = rel.optString("name", ""),
                            body = rel.optString("body", ""),
                            isPrerelease = rel.optBoolean("prerelease", false),
                            isDraft = rel.optBoolean("draft", false),
                            apkAssetName = apkName,
                            apkDownloadUrl = apkUrl,
                            apkSizeBytes = apkSize,
                            publishedAt = rel.optString("published_at", "")
                        )
                    )
                }
            }
        }
        selectBestRelease(candidates, currentVersionName, currentVersionCode, includeBeta)
    }
}

suspend fun downloadUpdateApk(
    context: Context,
    update: AppUpdateInfo,
    onProgress: (Float) -> Unit
): File = withContext(Dispatchers.IO) {
    if (!update.apkDownloadUrl.startsWith("https://")) {
        throw IllegalArgumentException("Update download link must use HTTPS.")
    }

    val updatesDir = File(context.cacheDir, APK_UPDATES_DIR).apply { mkdirs() }
    updatesDir.listFiles()?.forEach { child -> child.delete() }

    val tempFile = File(updatesDir, "update.apk.tmp")
    val finalFile = File(updatesDir, "update.apk")

    val client = baseUpdaterHttpClient.newBuilder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .build()

    val request = Request.Builder()
        .url(update.apkDownloadUrl)
        .header("User-Agent", "ABCD-Android")
        .get()
        .build()

    client.newCall(request).execute().use { response ->
        if (!response.isSuccessful) {
            throw RuntimeException("Download failed with HTTP ${response.code}.")
        }
        val body = response.body ?: throw RuntimeException("Empty download response.")
        val totalBytes = body.contentLength().takeIf { it > 0L } ?: update.apkSizeBytes
        var downloadedBytes = 0L
        var lastReportedPercent = -1

        try {
            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        downloadedBytes += read
                        if (downloadedBytes > MAX_APK_BYTES) {
                            throw IllegalArgumentException("Update APK is too large.")
                        }
                        output.write(buffer, 0, read)
                        if (totalBytes > 0L) {
                            val fraction = (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            val percent = (fraction * 100f).toInt()
                            if (percent != lastReportedPercent) {
                                lastReportedPercent = percent
                                withContext(Dispatchers.Main) { onProgress(fraction) }
                            }
                        }
                    }
                    output.flush()
                }
            }
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    if (!tempFile.renameTo(finalFile)) {
        tempFile.copyTo(finalFile, overwrite = true)
        tempFile.delete()
    }
    finalFile
}

fun canRequestPackageInstalls(context: Context): Boolean {
    // compat: runtime unknown-sources check was added in Android 8.0 (API 26)
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        context.packageManager.canRequestPackageInstalls()
    } else {
        true
    }
}

fun openUnknownAppSourcesSettings(context: Context) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}

fun launchApkInstaller(context: Context, apkFile: File) {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile
    )
    val intent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(intent)
}
