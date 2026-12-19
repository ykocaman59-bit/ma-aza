package com.magaza.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.security.MessageDigest

// Uygulama listesinin adresi (apps.json)
const val CATALOG_URL = "https://raw.githubusercontent.com/ykocaman59-bit/ma-aza/main/apps.json"

data class AppItem(
    val name: String,
    val packageName: String,
    val version: String,
    val description: String,
    val size: String,
    val category: String,
    val iconUrl: String,
    val screenshots: List<String>,
    val changelog: String,
    val apkUrl: String,
    val sha256: String
)

object Catalog {
    suspend fun load(): List<AppItem> = withContext(Dispatchers.IO) {
        val conn = URL(CATALOG_URL).openConnection().apply {
            connectTimeout = 15000
            readTimeout = 15000
            useCaches = false
        }
        val text = conn.getInputStream().bufferedReader().use { it.readText() }
        val arr = JSONObject(text).getJSONArray("apps")
        List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            val shots = o.optJSONArray("screenshots")
            AppItem(
                name = o.getString("name"),
                packageName = o.getString("packageName"),
                version = o.getString("version"),
                description = o.optString("description"),
                size = o.optString("size"),
                category = o.optString("category"),
                iconUrl = o.optString("iconUrl"),
                screenshots = if (shots == null) emptyList() else List(shots.length()) { shots.getString(it) },
                changelog = o.optString("changelog"),
                apkUrl = o.getString("apkUrl"),
                sha256 = o.getString("sha256")
            )
        }.sortedBy { it.name.lowercase() }
    }
}

object Installer {
    fun installedVersion(ctx: Context, pkg: String): String? = try {
        ctx.packageManager.getPackageInfo(pkg, 0).versionName
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    fun cleanup(ctx: Context) {
        File(ctx.cacheDir, "apks").listFiles()?.forEach { it.delete() }
    }

    fun open(ctx: Context, pkg: String) {
        ctx.packageManager.getLaunchIntentForPackage(pkg)?.let {
            ctx.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun uninstall(ctx: Context, pkg: String) {
        ctx.startActivity(
            Intent(Intent.ACTION_DELETE, Uri.parse("package:$pkg")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    /** APK'yı indirir ve SHA-256 hash'ini doğrular. Uyuşmazsa dosyayı siler ve hata verir. */
    suspend fun download(ctx: Context, item: AppItem, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            require(item.apkUrl.startsWith("https://")) { "Güvensiz bağlantı (HTTPS değil)" }
            val dir = File(ctx.cacheDir, "apks").apply { mkdirs() }
            val file = File(dir, "${item.packageName}.apk")
            val digest = MessageDigest.getInstance("SHA-256")
            val conn = URL(item.apkUrl).openConnection().apply {
                connectTimeout = 15000
                readTimeout = 30000
            }
            val total = conn.contentLengthLong
            var done = 0L
            var last = -1
            conn.getInputStream().use { input ->
                file.outputStream().use { out ->
                    val buf = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != last) {
                                last = pct
                                onProgress(pct / 100f)
                            }
                        }
                    }
                }
            }
            val hash = digest.digest().joinToString("") { "%02x".format(it) }
            if (!hash.equals(item.sha256.trim(), ignoreCase = true)) {
                file.delete()
                error("Dosya doğrulanamadı (hash uyuşmuyor)")
            }
            file
        }

    /** Kurulum ekranını açar. İzin yoksa ayar ekranına gönderir ve false döner. */
    fun install(ctx: Context, file: File): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return true
    }
}
