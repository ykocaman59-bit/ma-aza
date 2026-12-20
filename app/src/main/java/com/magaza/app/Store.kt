package com.magaza.app

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.net.Uri
import android.provider.Settings
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
    /** Kurulumu süren uygulamalar, hata/iptal mesajları ve kurulum sonrası yenileme sayacı */
    val installing = mutableStateMapOf<String, Boolean>()
    val messages = mutableStateMapOf<String, String>()
    val installTick = mutableIntStateOf(0)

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

    /** PackageInstaller ile kurar. İzin yoksa ayar ekranına gönderir ve false döner. */
    suspend fun install(ctx: Context, file: File, pkg: String): Boolean {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            return false
        }
        messages.remove(pkg)
        installing[pkg] = true
        try {
            withContext(Dispatchers.IO) {
                val installer = ctx.packageManager.packageInstaller
                val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
                params.setAppPackageName(pkg)
                if (Build.VERSION.SDK_INT >= 31) {
                    params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
                val id = installer.createSession(params)
                installer.openSession(id).use { session ->
                    file.inputStream().use { input ->
                        session.openWrite("apk", 0, file.length()).use { out ->
                            input.copyTo(out)
                            session.fsync(out)
                        }
                    }
                    val intent = Intent(ctx, InstallReceiver::class.java).setAction(InstallReceiver.ACTION)
                    val pi = PendingIntent.getBroadcast(
                        ctx, id, intent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                    )
                    session.commit(pi.intentSender)
                }
            }
        } catch (e: Exception) {
            installing.remove(pkg)
            messages[pkg] = "Kurulum başlatılamadı: ${e.message}"
        }
        return true
    }
}

/** Android'in kurulum sonucunu bildirdiği alıcı */
class InstallReceiver : BroadcastReceiver() {
    @Suppress("DEPRECATION")
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val pkg = intent.getStringExtra(PackageInstaller.EXTRA_PACKAGE_NAME)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm: Intent? = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                pkg?.let {
                    Installer.installing.remove(it)
                    Installer.messages.remove(it)
                }
                Installer.installTick.intValue++
            }
            PackageInstaller.STATUS_FAILURE_ABORTED -> {
                pkg?.let {
                    Installer.installing.remove(it)
                    Installer.messages[it] = "Kurulum iptal edildi."
                }
            }
            else -> {
                pkg?.let {
                    Installer.installing.remove(it)
                    val m = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE) ?: "bilinmeyen hata"
                    Installer.messages[it] = "Kurulum başarısız: $m"
                }
            }
        }
    }

    companion object {
        const val ACTION = "com.magaza.app.INSTALL_RESULT"
    }
}
