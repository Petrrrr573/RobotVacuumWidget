package com.eta.aquilowidget.update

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
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

data class ReleaseInfo(
    val tagName: String,
    val versionName: String,
    val apkUrl: String,
    val apkName: String,
    val isNewer: Boolean,
)

class GitHubUpdater(
    private val repoSlug: String = DEFAULT_REPO_SLUG,
) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    suspend fun checkLatestRelease(currentVersionName: String): ReleaseInfo =
        withContext(Dispatchers.IO) {
            if (repoSlug.isBlank() || !repoSlug.contains("/")) {
                throw IOException("GitHub repository is not configured.")
            }
            val url = "https://api.github.com/repos/$repoSlug/releases/latest"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AquiloControl-Android")
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    throw IOException("GitHub API ${response.code}: ${body.take(160)}")
                }
                val json = JSONObject(body)
                val tag = json.optString("tag_name", "").trim()
                val cleanTag = tag.removePrefix("v").removePrefix("V")
                val assets = json.optJSONArray("assets")
                var apkUrl = ""
                var apkName = "app-debug.apk"
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "")
                            apkName = name
                            break
                        }
                    }
                }
                if (apkUrl.isBlank()) {
                    throw IOException("Latest release ($tag) has no .apk asset attached.")
                }
                ReleaseInfo(
                    tagName = tag,
                    versionName = cleanTag,
                    apkUrl = apkUrl,
                    apkName = apkName,
                    isNewer = isNewerVersion(cleanTag, currentVersionName),
                )
            }
        }

    suspend fun downloadApk(context: Context, release: ReleaseInfo): File =
        withContext(Dispatchers.IO) {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { it.delete() }
            val outFile = File(updatesDir, release.apkName)

            val request = Request.Builder()
                .url(release.apkUrl)
                .header("User-Agent", "AquiloControl-Android")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IOException("Download failed: HTTP ${response.code}")
                }
                val body = response.body ?: throw IOException("Empty APK response")
                body.byteStream().use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
            }
            outFile
        }

    fun hasMatchingSignature(context: Context, apkFile: File): Boolean {
        return runCatching {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val installedInfo = pm.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES,
                )
                val archiveInfo = pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES,
                ) ?: return true
                val installedSigs = installedInfo.signingInfo?.apkContentsSigners
                    ?.map { it.toCharsString() }?.toSet().orEmpty()
                val archiveSigs = archiveInfo.signingInfo?.apkContentsSigners
                    ?.map { it.toCharsString() }?.toSet().orEmpty()
                if (installedSigs.isEmpty() || archiveSigs.isEmpty()) true
                else installedSigs.intersect(archiveSigs).isNotEmpty()
            } else {
                @Suppress("DEPRECATION")
                val installedInfo = pm.getPackageInfo(
                    context.packageName,
                    android.content.pm.PackageManager.GET_SIGNATURES,
                )
                @Suppress("DEPRECATION")
                val archiveInfo = pm.getPackageArchiveInfo(
                    apkFile.absolutePath,
                    android.content.pm.PackageManager.GET_SIGNATURES,
                ) ?: return true
                @Suppress("DEPRECATION")
                val installedSigs = installedInfo.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
                @Suppress("DEPRECATION")
                val archiveSigs = archiveInfo.signatures?.map { it.toCharsString() }?.toSet().orEmpty()
                if (installedSigs.isEmpty() || archiveSigs.isEmpty()) true
                else installedSigs.intersect(archiveSigs).isNotEmpty()
            }
        }.getOrDefault(true)
    }

    fun installApk(context: Context, apkFile: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(permIntent)
            return
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile,
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val rParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val cParts = current.split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(rParts.size, cParts.size)
        for (i in 0 until maxLen) {
            val r = rParts.getOrElse(i) { 0 }
            val c = cParts.getOrElse(i) { 0 }
            if (r > c) return true
            if (r < c) return false
        }
        return false
    }

    companion object {
        const val DEFAULT_REPO_SLUG = "Petrrrr573/RobotVacuumWidget"
    }
}
