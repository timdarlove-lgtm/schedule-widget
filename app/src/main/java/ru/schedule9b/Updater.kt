package ru.schedule9b

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Обновление из GitHub Releases: проверка, скачивание, установка.
object Updater {
    class Info(val code: Int, val name: String, val url: String)

    // Последний релиз. null — нет сети, нет релиза или это локальная сборка
    fun latest(): Info? = try {
        if (BuildConfig.REPO.isEmpty()) null else {
            val c = URL("https://api.github.com/repos/${BuildConfig.REPO}/releases/latest")
                .openConnection() as HttpURLConnection
            c.connectTimeout = 15000
            c.readTimeout = 15000
            c.setRequestProperty("Accept", "application/vnd.github+json")
            c.setRequestProperty("User-Agent", "Dnevnik")
            if (c.responseCode != 200) null else {
                val j = JSONObject(c.inputStream.bufferedReader().readText())
                val tag = j.getString("tag_name")
                val code = Regex("-b(\\d+)").find(tag)?.groupValues?.get(1)?.toIntOrNull()
                val assets = j.getJSONArray("assets")
                var url: String? = null
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.getString("name").endsWith(".apk")) url = a.getString("browser_download_url")
                }
                if (code == null || url == null) null
                else Info(code, tag.removePrefix("v").substringBefore("-b"), url)
            }
        }
    } catch (e: Exception) { null }

    fun download(ctx: Context, url: String, progress: (Int) -> Unit): File? = try {
        val dir = File(ctx.cacheDir, "updates").apply { mkdirs() }
        val out = File(dir, "Dnevnik.apk")
        out.delete()
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15000
        c.readTimeout = 30000
        c.setRequestProperty("User-Agent", "Dnevnik")
        if (c.responseCode != 200) null else {
            val total = c.contentLengthLong
            var done = 0L
            var last = -1
            c.inputStream.use { inp ->
                out.outputStream().use { o ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf)
                        if (n < 0) break
                        o.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct != last) { last = pct; progress(pct) }
                        }
                    }
                }
            }
            if (out.length() > 0) out else null
        }
    } catch (e: Exception) { null }

    fun canInstall(ctx: Context) = ctx.packageManager.canRequestPackageInstalls()

    // Открывает настройку «Установка неизвестных приложений» для Дневника
    fun askPermission(ctx: Context) {
        ctx.startActivity(
            Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    fun install(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        ctx.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
