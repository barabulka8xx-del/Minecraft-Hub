package com.xworldhub.launcher.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class VersionDownloadProgress(val downloaded: Long, val total: Long) {
    val fraction: Float get() = if (total > 0L) downloaded.toFloat() / total else 0f
}

data class InstalledGameVersion(
    val id: String,
    val directory: File,
    val hasMetadata: Boolean,
    val hasClient: Boolean
)

class MojangVersionRepository(private val context: Context) {
    private val root get() = File(context.filesDir, "minecraft/versions")

    suspend fun fetchVersions(): List<MinecraftVersion> = withContext(Dispatchers.IO) {
        val json = JSONObject(readUrl(MANIFEST_URL))
        val versions = json.getJSONArray("versions")
        buildList {
            for (index in 0 until versions.length()) {
                val item = versions.getJSONObject(index)
                add(
                    MinecraftVersion(
                        id = item.getString("id"),
                        type = item.getString("type"),
                        url = item.getString("url"),
                        time = item.optString("time"),
                        releaseTime = item.optString("releaseTime")
                    )
                )
            }
        }
    }

    suspend fun installedVersions(): List<InstalledGameVersion> = withContext(Dispatchers.IO) {
        if (!root.exists()) return@withContext emptyList()
        root.listFiles()?.filter { it.isDirectory }?.map { directory ->
            InstalledGameVersion(
                id = directory.name,
                directory = directory,
                hasMetadata = File(directory, "${directory.name}.json").isFile,
                hasClient = File(directory, "${directory.name}.jar").isFile
            )
        }?.sortedByDescending { it.id } ?: emptyList()
    }

    /**
     * Downloads Mojang's version metadata and client JAR only.
     * This is not a complete game installation: libraries, assets and runtime
     * still need to be resolved before the game can be launched.
     */
    suspend fun deleteVersion(versionId: String) = withContext(Dispatchers.IO) {
        require(versionId.matches(Regex("[A-Za-z0-9._-]+"))) { "Недопустимый идентификатор версии." }
        val directory = File(root, versionId).canonicalFile
        require(directory.parentFile == root.canonicalFile) { "Недопустимая папка версии." }
        if (directory.exists()) check(directory.deleteRecursively()) { "Не удалось удалить версию." }
    }

    suspend fun downloadClient(
        version: MinecraftVersion,
        onProgress: (VersionDownloadProgress) -> Unit
    ): InstalledGameVersion = withContext(Dispatchers.IO) {
        val directory = File(root, version.id).apply { mkdirs() }
        val metadataFile = File(directory, "${version.id}.json")
        val metadataText = readUrl(version.url)
        metadataFile.writeText(metadataText, Charsets.UTF_8)

        val metadata = JSONObject(metadataText)
        val downloads = metadata.getJSONObject("downloads")
        val client = downloads.getJSONObject("client")
        val clientUrl = client.getString("url")
        val expectedSha1 = client.optString("sha1").lowercase()
        val expectedSize = client.optLong("size", -1L)
        val jarFile = File(directory, "${version.id}.jar")
        val temporary = File(directory, "${version.id}.jar.part")

        try {
            downloadFile(clientUrl, temporary, expectedSize, onProgress)
            if (expectedSha1.isNotBlank()) {
                val actual = sha1(temporary)
                require(actual.equals(expectedSha1, ignoreCase = true)) {
                    "Проверка SHA-1 не пройдена. Файл повреждён."
                }
            }
            if (expectedSize > 0L) {
                require(temporary.length() == expectedSize) {
                    "Размер загруженного файла не совпадает с метаданными Mojang."
                }
            }
            if (jarFile.exists()) jarFile.delete()
            check(temporary.renameTo(jarFile)) { "Не удалось сохранить клиентский JAR." }
        } catch (error: Throwable) {
            temporary.delete()
            throw error
        }

        InstalledGameVersion(version.id, directory, metadataFile.isFile, jarFile.isFile)
    }

    private fun readUrl(address: String): String {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "XworldHub/0.1.0")
        }
        try {
            check(connection.responseCode in 200..299) {
                "Сервер Mojang ответил: HTTP ${connection.responseCode}"
            }
            return connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun downloadFile(
        address: String,
        destination: File,
        expectedSize: Long,
        onProgress: (VersionDownloadProgress) -> Unit
    ) {
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            requestMethod = "GET"
            setRequestProperty("User-Agent", "XworldHub/0.1.0")
        }
        try {
            check(connection.responseCode in 200..299) {
                "Ошибка загрузки: HTTP ${connection.responseCode}"
            }
            val total = connection.contentLengthLong.takeIf { it > 0L } ?: expectedSize
            connection.inputStream.use { input ->
                destination.outputStream().buffered().use { output ->
                    val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                    var downloaded = 0L
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloaded += count
                        onProgress(VersionDownloadProgress(downloaded, total))
                    }
                }
            }
        } finally {
            connection.disconnect()
        }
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

    companion object {
        private const val MANIFEST_URL =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"
    }
}
