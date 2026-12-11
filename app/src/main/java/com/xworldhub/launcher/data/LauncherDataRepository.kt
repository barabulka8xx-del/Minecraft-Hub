package com.xworldhub.launcher.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import java.util.zip.ZipInputStream

data class LauncherProfile(
    val id: String,
    val name: String,
    val versionId: String,
    val gameDirectory: String,
    val createdAt: Long
)

data class LocalGameItem(
    val name: String,
    val file: File,
    val sizeBytes: Long,
    val enabled: Boolean,
    val isDirectory: Boolean
)

data class LauncherSettings(
    val ramMb: Int = 2048,
    val renderer: String = "Авто",
    val renderDistance: Int = 8,
    val graphics: String = "Быстрая",
    val language: String = "Русский"
)

class LauncherDataRepository(private val context: Context) {
    private val root = File(context.filesDir, "minecraft")
    private val profilesFile get() = File(root, "profiles.json")
    private val savesDir get() = File(root, "saves")
    private val modsDir get() = File(root, "mods")
    private val resourcePacksDir get() = File(root, "resourcepacks")
    private val shaderPacksDir get() = File(root, "shaderpacks")
    private val backupsDir get() = File(root, "backups")
    private val preferences get() = context.getSharedPreferences("xworldhub_settings", Context.MODE_PRIVATE)

    suspend fun profiles(): List<LauncherProfile> = withContext(Dispatchers.IO) {
        if (!profilesFile.exists()) return@withContext emptyList()
        val array = JSONArray(profilesFile.readText())
        buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                add(LauncherProfile(
                    id = item.getString("id"),
                    name = item.getString("name"),
                    versionId = item.optString("versionId"),
                    gameDirectory = item.optString("gameDirectory"),
                    createdAt = item.optLong("createdAt")
                ))
            }
        }
    }

    suspend fun createProfile(name: String, versionId: String): LauncherProfile = withContext(Dispatchers.IO) {
        require(name.isNotBlank()) { "Укажи название профиля." }
        val current = profiles().toMutableList()
        val id = UUID.randomUUID().toString()
        val profile = LauncherProfile(id, name.trim(), versionId, "profiles/$id", System.currentTimeMillis())
        current.add(profile)
        saveProfiles(current)
        File(root, profile.gameDirectory).mkdirs()
        profile
    }

    suspend fun updateProfileVersion(id: String, versionId: String) = withContext(Dispatchers.IO) {
        val updated = profiles().map { profile ->
            if (profile.id == id) profile.copy(versionId = versionId) else profile
        }
        saveProfiles(updated)
    }

    suspend fun deleteProfile(id: String) = withContext(Dispatchers.IO) {
        val current = profiles().filterNot { it.id == id }
        saveProfiles(current)
        File(root, "profiles/$id").deleteRecursively()
    }

    suspend fun worlds(): List<LocalGameItem> = withContext(Dispatchers.IO) {
        listItems(savesDir, directoriesOnly = true)
    }

    suspend fun mods(): List<LocalGameItem> = withContext(Dispatchers.IO) {
        listItems(modsDir, directoriesOnly = false)
    }

    suspend fun resourcePacks(): List<LocalGameItem> = withContext(Dispatchers.IO) {
        listItems(resourcePacksDir, directoriesOnly = false)
    }

    suspend fun shaderPacks(): List<LocalGameItem> = withContext(Dispatchers.IO) {
        listItems(shaderPacksDir, directoriesOnly = false)
    }

    suspend fun importFile(uri: Uri, category: String): List<LocalGameItem> = withContext(Dispatchers.IO) {
        val directory = when (category) {
            "Ресурспаки" -> resourcePacksDir
            "Шейдеры" -> shaderPacksDir
            else -> modsDir
        }
        directory.mkdirs()
        var displayName: String? = null
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) displayName = cursor.getString(0)
        }
        val safeName = (displayName ?: "import-${System.currentTimeMillis()}.jar")
            .replace(Regex("[^A-Za-z0-9._ -]"), "_")
            .take(120)
        val destination = File(directory, safeName)
        val temporary = File(directory, safeName + ".part")
        context.contentResolver.openInputStream(uri)?.use { input ->
            temporary.outputStream().buffered().use { output -> input.copyTo(output) }
        } ?: error("Не удалось открыть выбранный файл.")
        check(temporary.renameTo(destination) || temporary.copyTo(destination, overwrite = true).exists()) {
            "Не удалось сохранить импортированный файл."
        }
        temporary.delete()
        listItems(directory, directoriesOnly = false)
    }

    suspend fun setModEnabled(item: LocalGameItem, enabled: Boolean): List<LocalGameItem> =
        withContext(Dispatchers.IO) {
            val targetName = if (enabled) item.file.name.removeSuffix(".disabled")
                else if (item.file.name.endsWith(".disabled")) item.file.name else item.file.name + ".disabled"
            val target = File(item.file.parentFile, targetName)
            if (target != item.file) check(item.file.renameTo(target)) { "Не удалось изменить состояние файла." }
            mods()
        }

    suspend fun settings(): LauncherSettings = withContext(Dispatchers.IO) {
        LauncherSettings(
            ramMb = preferences.getInt("ram_mb", 2048),
            renderer = preferences.getString("renderer", "Авто") ?: "Авто",
            renderDistance = preferences.getInt("render_distance", 8),
            graphics = preferences.getString("graphics", "Быстрая") ?: "Быстрая",
            language = preferences.getString("language", "Русский") ?: "Русский"
        )
    }

    suspend fun saveSettings(settings: LauncherSettings) = withContext(Dispatchers.IO) {
        preferences.edit()
            .putInt("ram_mb", settings.ramMb)
            .putString("renderer", settings.renderer)
            .putInt("render_distance", settings.renderDistance)
            .putString("graphics", settings.graphics)
            .putString("language", settings.language)
            .apply()
    }

    suspend fun createBackup(): File = withContext(Dispatchers.IO) {
        backupsDir.mkdirs()
        val output = File(backupsDir, "xworldhub-backup-${System.currentTimeMillis()}.zip")
        ZipOutputStream(FileOutputStream(output).buffered()).use { zip ->
            listOf(savesDir, File(root, "profiles"), File(root, "config"), modsDir, resourcePacksDir, shaderPacksDir, File(root, "modpacks"), profilesFile, File(root, "options.txt"), File(root, "servers.dat")).forEach { directory ->
                if (directory.exists()) zipDirectory(zip, directory, root)
            }
        }
        output
    }

    suspend fun importWorldArchive(uri: Uri): List<LocalGameItem> = withContext(Dispatchers.IO) {
        savesDir.mkdirs()
        val staging = File(savesDir, ".import-${System.currentTimeMillis()}").apply { mkdirs() }
        var expandedBytes = 0L
        var entryCount = 0
        try {
            val source = context.contentResolver.openInputStream(uri)
                ?: error("Не удалось открыть ZIP-архив.")
            ZipInputStream(source.buffered()).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount++
                    require(entryCount <= 50_000) { "В архиве слишком много файлов." }
                    val normalized = entry.name.replace(92.toChar(), '/')
                    require(!normalized.startsWith("/") && normalized.split('/').none { it == ".." }) {
                        "Архив содержит небезопасный путь."
                    }
                    val output = File(staging, normalized).canonicalFile
                    require(output.path.startsWith(staging.canonicalPath + File.separator)) {
                        "Архив пытается записать файл за пределами папки мира."
                    }
                    if (entry.isDirectory) {
                        output.mkdirs()
                    } else {
                        output.parentFile?.mkdirs()
                        output.outputStream().buffered().use { stream ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val count = zip.read(buffer)
                                if (count < 0) break
                                expandedBytes += count
                                require(expandedBytes <= 2L * 1024 * 1024 * 1024) {
                                    "Размер распакованного мира превышает 2 ГБ."
                                }
                                stream.write(buffer, 0, count)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            val levelFile = staging.walkTopDown().firstOrNull { it.isFile && it.name == "level.dat" }
                ?: error("В архиве не найден level.dat. Это не похоже на папку мира Minecraft.")
            val worldRoot = levelFile.parentFile ?: staging
            val suggestedName = if (worldRoot == staging) "Imported-${System.currentTimeMillis()}" else worldRoot.name
            val safeName = suggestedName.replace(Regex("[^A-Za-z0-9._ -]"), "_").take(80)
            var destination = File(savesDir, safeName)
            var suffix = 2
            while (destination.exists()) {
                destination = File(savesDir, "$safeName-$suffix")
                suffix++
            }
            check(worldRoot.copyRecursively(destination, overwrite = false)) {
                "Не удалось сохранить импортированный мир."
            }
            worlds()
        } finally {
            staging.deleteRecursively()
        }
    }

    suspend fun restoreBackup(backup: File): File = withContext(Dispatchers.IO) {
        val safeBackup = backup.canonicalFile
        require(safeBackup.parentFile == backupsDir.canonicalFile && safeBackup.isFile) {
            "Выбранный архив не находится в папке резервных копий XworldHub."
        }
        val safetyBackup = createBackup()
        val staging = File(root, ".restore-${System.currentTimeMillis()}").apply { mkdirs() }
        var expandedBytes = 0L
        try {
            ZipInputStream(safeBackup.inputStream().buffered()).use { zip ->
                var count = 0
                while (true) {
                    val entry = zip.nextEntry ?: break
                    count++
                    require(count <= 50_000) { "В архиве слишком много элементов." }
                    val relative = entry.name.replace(92.toChar(), '/')
                    val allowed = relative == "profiles.json" || relative == "options.txt" ||
                        relative == "servers.dat" || relative.startsWith("saves/") ||
                        relative.startsWith("profiles/") || relative.startsWith("config/") || relative.startsWith("mods/") || relative.startsWith("resourcepacks/") || relative.startsWith("shaderpacks/") || relative.startsWith("modpacks/")
                    require(allowed && !relative.startsWith("/") &&
                        relative.split('/').none { it == ".." }) {
                        "Архив содержит недопустимый путь: $relative"
                    }
                    val target = File(staging, relative).canonicalFile
                    require(target.path.startsWith(staging.canonicalPath + File.separator)) {
                        "Недопустимый путь в архиве."
                    }
                    if (entry.isDirectory) target.mkdirs()
                    else {
                        target.parentFile?.mkdirs()
                        target.outputStream().buffered().use { output ->
                            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                            while (true) {
                                val bytes = zip.read(buffer)
                                if (bytes < 0) break
                                expandedBytes += bytes
                                require(expandedBytes <= 2L * 1024 * 1024 * 1024) {
                                    "Распакованный архив превышает 2 ГБ."
                                }
                                output.write(buffer, 0, bytes)
                            }
                        }
                    }
                    zip.closeEntry()
                }
            }
            staging.walkTopDown().filter { it != staging }.forEach { source ->
                val destination = File(root, source.relativeTo(staging).invariantSeparatorsPath)
                if (source.isDirectory) destination.mkdirs()
                else {
                    destination.parentFile?.mkdirs()
                    source.copyTo(destination, overwrite = true)
                }
            }
        } finally {
            staging.deleteRecursively()
        }
        safetyBackup
    }

    suspend fun backups(): List<LocalGameItem> = withContext(Dispatchers.IO) {
        listItems(backupsDir, directoriesOnly = false)
    }

    private fun listItems(directory: File, directoriesOnly: Boolean): List<LocalGameItem> {
        if (!directory.exists()) directory.mkdirs()
        return directory.listFiles()?.filter { file ->
            if (directoriesOnly) file.isDirectory else file.isFile || file.isDirectory
        }?.sortedBy { it.name.lowercase() }?.map { file ->
            LocalGameItem(
                name = file.name.removeSuffix(".disabled"),
                file = file,
                sizeBytes = file.walkTopDown().filter { it.isFile }.sumOf { it.length() },
                enabled = !file.name.endsWith(".disabled"),
                isDirectory = file.isDirectory
            )
        } ?: emptyList()
    }

    private fun saveProfiles(profiles: List<LauncherProfile>) {
        root.mkdirs()
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(JSONObject().apply {
                put("id", profile.id)
                put("name", profile.name)
                put("versionId", profile.versionId)
                put("gameDirectory", profile.gameDirectory)
                put("createdAt", profile.createdAt)
            })
        }
        val temp = File(root, "profiles.json.tmp")
        temp.writeText(array.toString(2))
        check(temp.renameTo(profilesFile) || temp.copyTo(profilesFile, overwrite = true).exists()) {
            "Не удалось сохранить профили."
        }
        temp.delete()
    }

    private fun zipDirectory(zip: ZipOutputStream, directory: File, base: File) {
        directory.walkTopDown().filter { it.isFile }.forEach { file ->
            val relative = file.relativeTo(base).invariantSeparatorsPath
            zip.putNextEntry(ZipEntry(relative))
            file.inputStream().buffered().use { it.copyTo(zip) }
            zip.closeEntry()
        }
    }
}
