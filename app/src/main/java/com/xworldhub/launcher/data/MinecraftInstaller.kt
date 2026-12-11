package com.xworldhub.launcher.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

data class InstallProgress(
    val phase: String,
    val completed: Int,
    val total: Int
) {
    val fraction: Float get() = if (total == 0) 0f else completed.toFloat() / total
}

data class InstallReport(
    val versionId: String,
    val librariesDownloaded: Int,
    val assetsDownloaded: Int,
    val skippedLibraries: Int,
    val requiresJavaRuntime: Boolean
)

/**
 * Resolves Mojang library artifacts and indexed assets for a version.
 * Native classifiers and a Java runtime are deliberately not installed here:
 * Android needs a device-compatible runtime and launcher-specific native setup.
 */
class MinecraftInstaller(private val context: Context) {
    private val gameRoot get() = File(context.filesDir, "minecraft")
    private val versionsRoot get() = File(gameRoot, "versions")
    private val librariesRoot get() = File(gameRoot, "libraries")
    private val assetsRoot get() = File(gameRoot, "assets")

    suspend fun installLibrariesAndAssets(
        versionId: String,
        onProgress: (InstallProgress) -> Unit
    ): InstallReport = withContext(Dispatchers.IO) {
        val versionDirectory = File(versionsRoot, versionId)
        val metadataFile = File(versionDirectory, "$versionId.json")
        require(metadataFile.isFile) { "Сначала скачай метаданные версии и клиентский JAR." }
        val metadata = JSONObject(metadataFile.readText())

        val libraries = metadata.optJSONArray("libraries")
        var librariesDownloaded = 0
        var skippedLibraries = 0
        val libraryTasks = mutableListOf<Pair<String, File>>()
        if (libraries != null) {
            for (i in 0 until libraries.length()) {
                val library = libraries.getJSONObject(i)
                if (!isAllowedOnLinux(library)) {
                    skippedLibraries++
                    continue
                }
                val artifact = library.optJSONObject("downloads")?.optJSONObject("artifact")
                if (artifact != null) {
                    val relativePath = artifact.optString("path")
                    val url = artifact.optString("url")
                    if (relativePath.isNotBlank() && url.isNotBlank()) {
                        libraryTasks += url to safeChild(librariesRoot, relativePath)
                    }
                } else if (library.has("downloads")) {
                    skippedLibraries++
                } else {
                    val name = library.optString("name")
                    val parts = name.split(":")
                    if (parts.size >= 3) {
                        val groupPath = parts[0].replace('.', '/')
                        val artifactName = parts[1]
                        val version = parts[2]
                        val classifier = if (parts.size >= 4) "-${parts[3]}" else ""
                        val relative = "$groupPath/$artifactName/$version/$artifactName-$version$classifier.jar"
                        val base = library.optString("url", "https://libraries.minecraft.net/")
                        libraryTasks += base.trimEnd('/') + "/" + relative to safeChild(librariesRoot, relative)
                    }
                }
            }
        }

        libraryTasks.forEachIndexed { index, task ->
            val (url, target) = task
            val sha = libraryShaForPath(metadata, target)
            val existingIsValid = target.isFile && (sha.isNullOrBlank() || sha1(target).equals(sha, true))
            if (!existingIsValid) {
                if (target.exists()) target.delete()
                downloadVerified(url, target, sha)
                librariesDownloaded++
            }
            onProgress(InstallProgress("Библиотеки", index + 1, libraryTasks.size))
        }

        val assetIndex = metadata.optJSONObject("assetIndex")
            ?: return@withContext InstallReport(versionId, librariesDownloaded, 0, skippedLibraries, true)
        val assetIndexId = assetIndex.optString("id")
        val assetIndexUrl = assetIndex.optString("url")
        require(assetIndexId.isNotBlank() && assetIndexUrl.isNotBlank()) {
            "В метаданных отсутствует индекс игровых ресурсов."
        }
        val indexFile = File(File(assetsRoot, "indexes"), "$assetIndexId.json")
        val indexSha1 = assetIndex.optString("sha1")
        val indexIsValid = indexFile.isFile && (indexSha1.isBlank() || sha1(indexFile).equals(indexSha1, true))
        if (!indexIsValid) {
            if (indexFile.exists()) indexFile.delete()
            downloadVerified(assetIndexUrl, indexFile, indexSha1)
        }
        val indexJson = JSONObject(indexFile.readText())
        val objects = indexJson.optJSONObject("objects") ?: JSONObject()
        val assetTasks = mutableListOf<Pair<String, File>>()
        val keys = objects.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val item = objects.getJSONObject(key)
            val hash = item.getString("hash")
            if (hash.length >= 2) {
                val target = File(File(assetsRoot, "objects"), hash.substring(0, 2) + "/" + hash)
                val existingIsValid = target.isFile && sha1(target).equals(hash, true)
                if (!existingIsValid) assetTasks +=
                    "https://resources.download.minecraft.net/${hash.substring(0, 2)}/$hash" to target
            }
        }

        assetTasks.forEachIndexed { index, task ->
            downloadVerified(task.first, task.second, task.first.substringAfterLast('/'))
            onProgress(InstallProgress("Игровые ресурсы", index + 1, assetTasks.size))
        }

        InstallReport(
            versionId = versionId,
            librariesDownloaded = librariesDownloaded,
            assetsDownloaded = assetTasks.size,
            skippedLibraries = skippedLibraries,
            requiresJavaRuntime = true
        )
    }

    private fun isAllowedOnLinux(library: JSONObject): Boolean {
        val rules = library.optJSONArray("rules") ?: return true
        var allowed = false
        for (i in 0 until rules.length()) {
            val rule = rules.getJSONObject(i)
            val os = rule.optJSONObject("os")
            val nameMatches = os == null || !os.has("name") || os.optString("name") == "linux"
            val arch = os?.optString("arch")
            val archMatches = arch.isNullOrBlank() || arch == "x86_64"
            if (nameMatches && archMatches) allowed = rule.optString("action") == "allow"
        }
        return allowed
    }

    private fun libraryShaForPath(metadata: JSONObject, target: File): String? {
        val libraries = metadata.optJSONArray("libraries") ?: return null
        for (i in 0 until libraries.length()) {
            val artifact = libraries.getJSONObject(i).optJSONObject("downloads")?.optJSONObject("artifact")
            if (artifact != null && artifact.optString("path").let { safeChild(librariesRoot, it) == target }) {
                return artifact.optString("sha1").takeIf { it.isNotBlank() }
            }
        }
        return null
    }

    private fun safeChild(parent: File, relative: String): File {
        val root = parent.canonicalFile
        val child = File(root, relative).canonicalFile
        require(child.path.startsWith(root.path + File.separator)) { "Недопустимый путь файла библиотеки." }
        return child
    }

    private fun downloadVerified(address: String, destination: File, expectedSha1: String?) {
        destination.parentFile?.mkdirs()
        val temporary = File(destination.parentFile, destination.name + ".part")
        val connection = (URL(address).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 60_000
            setRequestProperty("User-Agent", "XworldHub/0.1.0")
        }
        try {
            check(connection.responseCode in 200..299) { "Ошибка загрузки ресурса: HTTP ${connection.responseCode}" }
            connection.inputStream.use { input ->
                temporary.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            if (!expectedSha1.isNullOrBlank() && expectedSha1.length == 40) {
                val actual = sha1(temporary)
                require(actual.equals(expectedSha1, true)) { "Проверка SHA-1 не пройдена для ${destination.name}" }
            }
            if (destination.exists()) destination.delete()
            check(temporary.renameTo(destination)) { "Не удалось сохранить ${destination.name}" }
        } catch (error: Throwable) {
            temporary.delete()
            throw error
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
}
