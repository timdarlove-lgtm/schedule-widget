package ru.schedule9b

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.EditText
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import kotlin.concurrent.thread

/** Нужен отдельный провайдер для файла обновления. */
class UpdateFileProvider : FileProvider()

/**
 * Проверка обновления по GitHub Releases: каждая сборка выкладывает Dnevnik.apk в релиз.
 * Если релиз новее установленной версии, приложение скачивает файл и открывает установку поверх старой.
 */
object AppUpdate {
    private class Release(val tag: String, val publishedMs: Long, val apkUrl: String, val size: Long)

    private fun sp(c: Context) = c.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun repo(c: Context): String =
        (sp(c).getString("repo", "") ?: "").ifEmpty { c.getString(R.string.update_repo) }

    fun versionName(c: Context): String =
        runCatching { c.packageManager.getPackageInfo(c.packageName, 0).versionName }.getOrNull() ?: "?"

    private val repoRe = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")

    /** Окно, где человек вписывает «логин/репозиторий» (один раз). */
    fun askRepo(a: Activity, then: (() -> Unit)? = null) {
        val input = EditText(a).apply {
            setText(repo(a))
            hint = "логин/репозиторий"
            setSingleLine()
        }
        AlertDialog.Builder(a)
            .setTitle("Где лежат обновления")
            .setMessage("Адрес репозитория на GitHub без https://github.com/. Например: ivan/schedule-widget")
            .setView(input)
            .setPositiveButton("Сохранить") { _, _ ->
                val v = input.text.toString().trim().trim('/')
                if (repoRe.matches(v)) { sp(a).edit().putString("repo", v).apply(); then?.invoke() }
                else Toast.makeText(a, "Нужно в виде логин/репозиторий", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Отмена", null).show()
    }

    fun check(a: Activity) {
        val repo = repo(a)
        if (!repoRe.matches(repo)) { askRepo(a) { check(a) }; return }
        Toast.makeText(a, "Проверяю обновление…", Toast.LENGTH_SHORT).show()
        thread {
            val r = runCatching { latest(repo) }
            a.runOnUiThread {
                if (a.isFinishing) return@runOnUiThread
                val rel = r.getOrNull()
                if (rel == null) {
                    AlertDialog.Builder(a).setTitle("Не получилось проверить")
                        .setMessage((r.exceptionOrNull()?.message ?: "нет связи") + "\n\nРепозиторий: $repo")
                        .setPositiveButton("Ок", null)
                        .setNeutralButton("Сменить репозиторий") { _, _ -> askRepo(a) { check(a) } }.show()
                    return@runOnUiThread
                }
                val installed = runCatching { a.packageManager.getPackageInfo(a.packageName, 0).lastUpdateTime }.getOrDefault(0L)
                if (rel.publishedMs <= installed + 120_000L) {
                    AlertDialog.Builder(a).setTitle("Обновлений нет")
                        .setMessage("У тебя последняя сборка: ${rel.tag}.").setPositiveButton("Ок", null).show()
                } else {
                    val mb = if (rel.size > 0) " (${rel.size / 1_000_000} МБ)" else ""
                    AlertDialog.Builder(a).setTitle("Есть новая версия")
                        .setMessage("${rel.tag}$mb\nУстановится поверх старой, данные сохранятся.")
                        .setPositiveButton("Обновить") { _, _ -> download(a, rel) }
                        .setNegativeButton("Позже", null).show()
                }
            }
        }
    }

    private fun latest(repo: String): Release {
        val c = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
        c.setRequestProperty("Accept", "application/vnd.github+json")
        c.setRequestProperty("User-Agent", "dnevnik-app")
        c.connectTimeout = 10000
        c.readTimeout = 15000
        when (c.responseCode) {
            200 -> {}
            404 -> error("репозиторий или релиз не найден (если репозиторий закрытый, проверка не работает)")
            else -> error("GitHub ответил ${c.responseCode}")
        }
        val j = JSONObject(c.inputStream.bufferedReader().readText())
        val assets = j.getJSONArray("assets")
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            if (a.getString("name").endsWith(".apk", true)) {
                return Release(
                    j.optString("tag_name"),
                    Instant.parse(j.getString("published_at")).toEpochMilli(),
                    a.getString("browser_download_url"),
                    a.optLong("size")
                )
            }
        }
        error("в релизе нет apk-файла")
    }

    private fun download(a: Activity, rel: Release) {
        val dlg = AlertDialog.Builder(a).setTitle("Скачиваю обновление").setMessage("0%").setCancelable(false).create()
        dlg.show()
        thread {
            val res = runCatching {
                val dir = File(a.cacheDir, "updates").apply { mkdirs() }
                dir.listFiles()?.forEach { it.delete() }
                val file = File(dir, "Dnevnik.apk")
                val c = URL(rel.apkUrl).openConnection() as HttpURLConnection
                c.setRequestProperty("User-Agent", "dnevnik-app")
                c.connectTimeout = 15000
                c.readTimeout = 30000
                val total = c.contentLengthLong.takeIf { it > 0 } ?: rel.size
                c.inputStream.use { i ->
                    file.outputStream().use { o ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        var last = -1
                        while (true) {
                            val n = i.read(buf)
                            if (n < 0) break
                            o.write(buf, 0, n)
                            done += n
                            val pct = if (total > 0) (done * 100 / total).toInt() else 0
                            if (pct != last) { last = pct; a.runOnUiThread { dlg.setMessage("$pct%") } }
                        }
                    }
                }
                file
            }
            a.runOnUiThread {
                dlg.dismiss()
                val f = res.getOrNull()
                if (f != null && f.length() > 100_000) install(a, f)
                else Toast.makeText(a, "Не скачалось: ${res.exceptionOrNull()?.message ?: "файл пустой"}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun install(a: Activity, f: File) {
        if (Build.VERSION.SDK_INT >= 26 && !a.packageManager.canRequestPackageInstalls()) {
            Toast.makeText(a, "Разреши установку из Дневника и нажми «Проверить обновление» ещё раз", Toast.LENGTH_LONG).show()
            a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
            return
        }
        val uri = FileProvider.getUriForFile(a, "${a.packageName}.apkupdates", f)
        a.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
