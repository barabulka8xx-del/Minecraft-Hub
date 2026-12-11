package com.xworldhub.launcher.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.util.zip.ZipInputStream

data class ModrinthProject(
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val downloads: Long,
    val iconUrl: String
)

data class ModrinthDownloadResult(val file: File, val versionName: String)

class ModrinthRepository(context: Context) {
    private val modsDirectory = File(context.filesDir, "minecraft/mods")

    suspend fun searchMods(query: String): List<ModrinthProject> = withContext(Dispatchers.IO) {
        require(query.isNotBlank()) { "Введи название мода для поиска." }
        val encodedQuery = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val facets = URLEncoder.encode("[[\"project_type:mod\"]]", StandardCharsets.UTF_8.name())
        val json = JSONObject(readText("https://api.modrinth.com/v2/search?query=$encodedQuery&facets=$facets&limit=30"))
        val hits = json.getJSONArray("hits")
        buildList {
            for (i in 0 until hits.length()) {
                val item = hits.getJSONObject(i)
                add(ModrinthProject(
                    id = item.getString("project_id"),
                    slug = item.optString("slug"),
                    title = item.optString("title", item.optString("slug")),
                    description = item.optString("description"),
                    downloads = item.optLong("downloads"),
                    iconUrl = item.optString("icon_url")
                ))
            }
        }
    }

    suspend fun searchModpacks(query: String): List<ModrinthProject> = withContext(Dispatchers.IO) {
        require(query.isNotBlank()) { "Введи название сборки для поиска." }
        val encodedQuery = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val facets = URLEncoder.encode("[[\"project_type:modpack\"]]", StandardCharsets.UTF_8.name())
        val json = JSONObject(readText("https://api.modrinth.com/v2/search?query=$encodedQuery&facets=$facets&limit=30"))
        val hits = json.getJSONArray("hits")
        buildList {
            for (i in 0 until hits.length()) {
                val item = hits.getJSONObject(i)
                add(ModrinthProject(
                    id = item.getString("project_id"),
                    slug = item.optString("slug"),
                    title = item.optString("title", item.optString("slug")),
                    description = item.optString("description"),
                    downloads = item.optLong("downloads"),
                    iconUrl = item.optString("icon_url")
                ))
            }
        }
    }

    suspend fun downloadModpack(project: ModrinthProject, gameVersion: String): File = withContext(Dispatchers.IO) {
        require(gameVersion.isNotBlank()) { "Выбери версию Minecraft перед установкой сборки." }
        val versionsParam = URLEncoder.encode(JSONArray().put(gameVersion).toString(), StandardCharsets.UTF_8.name())
        val versions = JSONArray(readText(
            "https://api.modrinth.com/v2/project/${project.id}/version?game_versions=$versionsParam"
        ))
        require(versions.length() > 0) { "Для этой версии Minecraft сборка не найдена." }
        val version = versions.getJSONObject(0)
        val files = version.getJSONArray("files")
        val mrpack = (0 until files.length()).map { files.getJSONObject(it) }
            .firstOrNull { it.optString("filename").endsWith(".mrpack", true) }
            ?: error("У сборки нет файла .mrpack.")
        val safeSlug = project.slug.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80)
        val archive = File(modsDirectory, "$safeSlug.mrpack")
        modsDirectory.mkdirs()
        download(mrpack.getString("url"), archive)
        val packRoot = File(File(contextFilesRoot(), "modpacks"), safeSlug).apply { mkdirs() }
        val manifestBytes = java.io.ByteArrayOutputStream()
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name == "modrinth.index.json") zip.copyTo(manifestBytes)
                zip.closeEntry()
            }
        }
        require(manifestBytes.size() > 0) { "В .mrpack отсутствует modrinth.index.json." }
        val manifest = JSONObject(manifestBytes.toString(Charsets.UTF_8.name()))
        val packFiles = manifest.optJSONArray("files") ?: JSONArray()
        for (i in 0 until packFiles.length()) {
            val item = packFiles.getJSONObject(i)
            if (item.optJSONObject("env")?.optString("client") == "unsupported") continue
            val path = item.getString("path")
            val target = safePackFile(packRoot, path)
            val urls = item.optJSONArray("downloads") ?: JSONArray()
            if (urls.length() == 0) continue
            val url = urls.getString(0)
            val temporary = File(target.parentFile, target.name + ".part")
            target.parentFile?.mkdirs()
            download(url, temporary)
            val expected = item.optJSONObject("hashes")?.optString("sha1")
            if (!expected.isNullOrBlank()) require(sha1(temporary).equals(expected, true)) {
                "Проверка SHA-1 не пройдена: ${target.name}"
            }
            if (target.exists()) target.delete()
            check(temporary.renameTo(target)) { "Не удалось сохранить ${target.name}" }
        }
        ZipInputStream(archive.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name.startsWith("overrides/")) {
                    val relative = entry.name.removePrefix("overrides/")
                    if (relative.isNotBlank()) {
                        val target = safePackFile(packRoot, relative)
                        if (entry.isDirectory) target.mkdirs()
                        else {
                            target.parentFile?.mkdirs()
                            target.outputStream().buffered().use { output -> zip.copyTo(output) }
                        }
                    }
                }
                zip.closeEntry()
            }
        }
        archive.delete()
        packRoot
    }

    private fun contextFilesRoot(): File = modsDirectory.parentFile ?: modsDirectory

    private fun safePackFile(root: File, relative: String): File {
        require(!relative.startsWith("/") && relative.split('/').none { it == ".." }) {
            "Сборка содержит небезопасный путь."
        }
        val base = root.canonicalFile
        val target = File(base, relative).canonicalFile
        require(target.path.startsWith(base.path + File.separator)) { "Недопустимый путь файла сборки." }
        return target
    }

    suspend fun downloadLatestCompatible(
        project: ModrinthProject,
        gameVersion: String,
        loader: String
    ): ModrinthDownloadResult = withContext(Dispatchers.IO) {
        require(gameVersion.isNotBlank()) { "Сначала выбери версию Minecraft внизу лаунчера." }
        val gameVersions = URLEncoder.encode(JSONArray().put(gameVersion).toString(), StandardCharsets.UTF_8.name())
        val loaders = URLEncoder.encode(JSONArray().put(loader.lowercase()).toString(), StandardCharsets.UTF_8.name())
        val versions = JSONArray(readText(
            "https://api.modrinth.com/v2/project/${project.id}/version?game_versions=$gameVersions&loaders=$loaders"
        ))
        require(versions.length() > 0) { "Для этой версии Minecraft и загрузчика совместимый файл не найден." }
        val version = versions.getJSONObject(0)
        val files = version.getJSONArray("files")
        require(files.length() > 0) { "У версии мода нет доступных файлов." }
        val fileInfo = files.getJSONObject(0)
        val fileName = fileInfo.getString("filename").replace(Regex("[^A-Za-z0-9._-]"), "_")
        val address = fileInfo.getString("url")
        val expectedSha1 = fileInfo.optJSONObject("hashes")?.optString("sha1")
        modsDirectory.mkdirs()
        val target = File(modsDirectory, fileName)
        val temporary = File(modsDirectory, fileName + ".part")
        download(address, temporary)
        if (!expectedSha1.isNullOrBlank()) {
            require(sha1(temporary).equals(expectedSha1, true)) {
                "Проверка SHA-1 мода не пройдена."
            }
        }
        if (target.exists()) target.delete()
        check(temporary.renameTo(target)) { "Не удалось сохранить файл мода." }
        ModrinthDownloadResult(target, version.optString("name", version.optString("version_number")))
    }

    private fun readText(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 25_000
            setRequestProperty("User-Agent", "XworldHub/0.1.0 (launcher)")
        }
        try {
            check(connection.responseCode in 200..299) { "Modrinth: HTTP ${connection.responseCode}" }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally { connection.disconnect() }
    }

    private fun download(address: String, target: File) {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "XworldHub/0.1.0 (launcher)")
        }
        try {
            check(connection.responseCode in 200..299) { "Ошибка скачивания мода: HTTP ${connection.responseCode}" }
            connection.inputStream.use { input ->
                target.outputStream().buffered().use { output -> input.copyTo(output) }
            }
        } catch (error: Throwable) {
            target.delete()
            throw error
        } finally { connection.disconnect() }
    }

    private fun sha1(file: File): String {
        val digest = MessageDigest.getInstance("SHA-1")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
