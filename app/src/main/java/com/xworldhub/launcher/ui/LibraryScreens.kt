package com.xworldhub.launcher.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xworldhub.launcher.data.*
import com.xworldhub.launcher.data.ModrinthRepository
import kotlinx.coroutines.launch
import java.io.File

private val LibraryAccent = Color(0xFF9B55FF)
private val LibraryPanel = Color(0xD90B0C16)
private val LibraryMuted = Color(0xFFAAA8B8)

@Composable
fun ProfilesScreen(repository: LauncherDataRepository, selectedVersion: String?, availableVersions: List<String>, onSelectVersion: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var profiles by remember { mutableStateOf(emptyList<LauncherProfile>()) }
    var name by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var expandedProfileId by remember { mutableStateOf<String?>(null) }

    fun refresh() { scope.launch { profiles = repository.profiles() } }
    LaunchedEffect(repository) { refresh() }

    Column(Modifier.fillMaxSize().background(LibraryPanel, RoundedCornerShape(18.dp))
        .border(1.dp, Color(0x55474A59), RoundedCornerShape(18.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Профили", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("Отдельные игровые папки и выбранные версии", color = LibraryMuted, fontSize = 12.sp)
            }
            Button(onClick = { showCreate = true }, colors = ButtonDefaults.buttonColors(containerColor = LibraryAccent)) {
                Icon(Icons.Default.Add, null); Spacer(Modifier.width(5.dp)); Text("Создать")
            }
        }
        error?.let { Text(it, color = Color(0xFFFF8B8B)) }
        Spacer(Modifier.height(12.dp))
        if (profiles.isEmpty()) EmptyLibrary("Профилей пока нет", "Создай профиль, чтобы разделить игровые сборки.")
        LazyColumn(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(profiles, key = { it.id }) { profile ->
                Row(Modifier.fillMaxWidth().background(Color(0x88232635), RoundedCornerShape(10.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(profile.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                        Text("Версия: ${profile.versionId.ifBlank { "не выбрана" }}", color = LibraryMuted, fontSize = 11.sp)
                        Text("Папка: ${profile.gameDirectory}", color = LibraryMuted, fontSize = 10.sp)
                    }
                    Box {
                        TextButton(onClick = { expandedProfileId = profile.id }) { Text("Версия") }
                        DropdownMenu(expanded = expandedProfileId == profile.id,
                            onDismissRequest = { expandedProfileId = null }) {
                            availableVersions.forEach { version ->
                                DropdownMenuItem(text = { Text(version) }, onClick = {
                                    expandedProfileId = null
                                    scope.launch {
                                        repository.updateProfileVersion(profile.id, version)
                                        onSelectVersion(version)
                                        refresh()
                                    }
                                })
                            }
                        }
                    }
                    TextButton(onClick = {
                        if (profile.versionId.isNotBlank()) onSelectVersion(profile.versionId)
                    }) { Text("Активировать") }
                    IconButton(onClick = { scope.launch { repository.deleteProfile(profile.id); refresh() } }) {
                        Icon(Icons.Default.DeleteOutline, "Удалить", tint = Color(0xFFFF8B8B))
                    }
                }
            }
        }
    }
    if (showCreate) AlertDialog(
        onDismissRequest = { showCreate = false },
        title = { Text("Новый профиль") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Название") }, singleLine = true)
                Text("Версия: ${selectedVersion ?: "не выбрана"}", color = LibraryMuted, fontSize = 12.sp)
                Text("Профиль создаёт отдельную папку. Это пока не отдельная полная установка игры.", color = LibraryMuted, fontSize = 11.sp)
                error?.let { Text(it, color = Color.Red) }
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && name.isNotBlank(), onClick = {
                busy = true
                scope.launch {
                    try { repository.createProfile(name, selectedVersion.orEmpty()); name = ""; showCreate = false; refresh() }
                    catch (e: Exception) { error = e.message }
                    finally { busy = false }
                }
            }) { Text("Создать") }
        },
        dismissButton = { TextButton(onClick = { showCreate = false }) { Text("Отмена") } }
    )
}

@Composable
fun WorldsScreen(repository: LauncherDataRepository) {
    var worlds by remember { mutableStateOf(emptyList<LocalGameItem>()) }
    var backups by remember { mutableStateOf(emptyList<LocalGameItem>()) }
    var status by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var backupToRestore by remember { mutableStateOf<LocalGameItem?>(null) }
    val scope = rememberCoroutineScope()
    val worldImportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            busy = true
            try {
                worlds = repository.importWorldArchive(uri)
                backups = repository.backups()
                status = "Мир импортирован."
            } catch (e: Exception) { status = e.message }
            finally { busy = false }
        }
    }
    fun refresh() { scope.launch { worlds = repository.worlds(); backups = repository.backups() } }
    LaunchedEffect(repository) { refresh() }

    Column(Modifier.fillMaxSize().background(LibraryPanel, RoundedCornerShape(18.dp))
        .border(1.dp, Color(0x55474A59), RoundedCornerShape(18.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Миры и резервные копии", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Локальная библиотека XworldHub", color = LibraryMuted, fontSize = 12.sp)
            }
            OutlinedButton(enabled = !busy, onClick = { worldImportLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed")) }) {
                Icon(Icons.Default.FolderOpen, null); Spacer(Modifier.width(5.dp)); Text("Импорт мира")
            }
            Button(enabled = !busy, onClick = {
                busy = true
                scope.launch {
                    try { val file = repository.createBackup(); status = "Архив создан: ${file.name}"; refresh() }
                    catch (e: Exception) { status = e.message }
                    finally { busy = false }
                }
            }, colors = ButtonDefaults.buttonColors(containerColor = LibraryAccent)) {
                Icon(Icons.Default.Backup, null); Spacer(Modifier.width(5.dp)); Text("Бэкап")
            }
        }
        status?.let { Text(it, color = Color(0xFF9FE0B0), fontSize = 11.sp) }
        Spacer(Modifier.height(12.dp))
        Text("МИРЫ", color = LibraryMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        if (worlds.isEmpty()) EmptyLibrary("Папка миров пока пуста", "Ожидаем импорта или установки игрового окружения.")
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            items(worlds, key = { it.file.absolutePath }) { item -> LibraryFileRow(item) }
        }
        Spacer(Modifier.height(8.dp))
        Text("РЕЗЕРВНЫЕ КОПИИ · ${backups.size}", color = LibraryMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        LazyColumn(Modifier.heightIn(max = 115.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            items(backups, key = { it.file.absolutePath }) { item ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { LibraryFileRow(item) }
                    IconButton(enabled = !busy, onClick = { backupToRestore = item }) {
                        Icon(Icons.Default.Restore, "Восстановить", tint = Color(0xFF9FE0B0))
                    }
                }
            }
        }
        Text("Перед восстановлением автоматически создаётся страховочная копия текущих данных.", color = LibraryMuted, fontSize = 10.sp)
    }
    backupToRestore?.let { selected ->
        AlertDialog(
            onDismissRequest = { if (!busy) backupToRestore = null },
            title = { Text("Восстановить резервную копию?") },
            text = { Text("Текущие миры и конфигурации будут заменены содержимым архива. Перед этим XworldHub создаст дополнительную копию текущих данных.") },
            confirmButton = {
                TextButton(enabled = !busy, onClick = {
                    busy = true
                    scope.launch {
                        try {
                            val safety = repository.restoreBackup(selected.file)
                            status = "Данные восстановлены. Страховочная копия: ${safety.name}"
                            backupToRestore = null
                            refresh()
                        } catch (e: Exception) { status = e.message }
                        finally { busy = false }
                    }
                }) { Text("Восстановить") }
            },
            dismissButton = { TextButton(enabled = !busy, onClick = { backupToRestore = null }) { Text("Отмена") } }
        )
    }
}

@Composable
fun ModsScreen(repository: LauncherDataRepository, modrinthRepository: ModrinthRepository, selectedVersion: String?) {
    var mods by remember { mutableStateOf(emptyList<LocalGameItem>()) }
    var resources by remember { mutableStateOf(emptyList<LocalGameItem>()) }
    var shaders by remember { mutableStateOf(emptyList<LocalGameItem>()) }
    var tab by remember { mutableStateOf("Моды") }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                when (tab) {
                    "Ресурспаки" -> { repository.importFile(uri, tab); resources = repository.resourcePacks() }
                    "Шейдеры" -> { repository.importFile(uri, tab); shaders = repository.shaderPacks() }
                    else -> { repository.importFile(uri, tab); mods = repository.mods() }
                }
                error = null
            } catch (e: Exception) { error = e.message }
        }
    }
    fun refresh() { scope.launch { mods = repository.mods(); resources = repository.resourcePacks(); shaders = repository.shaderPacks() } }
    LaunchedEffect(repository, tab) { if (tab != "Каталог") refresh() }
    val current = when (tab) { "Ресурспаки" -> resources; "Шейдеры" -> shaders; else -> mods }

    Column(Modifier.fillMaxSize().background(LibraryPanel, RoundedCornerShape(18.dp))
        .border(1.dp, Color(0x55474A59), RoundedCornerShape(18.dp)).padding(18.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Контент игры", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                Text("Моды, ресурспаки и шейдеры", color = LibraryMuted, fontSize = 12.sp)
            }
            if (tab != "Каталог") {
                Button(onClick = { importLauncher.launch(arrayOf("*/*")) },
                    colors = ButtonDefaults.buttonColors(containerColor = LibraryAccent)) {
                    Icon(Icons.Default.FileOpen, null); Spacer(Modifier.width(5.dp)); Text("Импорт")
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("Моды", "Ресурспаки", "Шейдеры", "Каталог").forEach { value ->
                FilterChip(selected = tab == value, onClick = { tab = value }, label = { Text(value) })
            }
        }
        error?.let { Text(it, color = Color(0xFFFF8B8B)) }
        if (tab == "Каталог") {
            ModrinthCatalogScreen(modrinthRepository, selectedVersion)
        } else {
            if (current.isEmpty()) EmptyLibrary("Пока ничего нет", "Добавленные сюда файлы появятся в этом списке.")
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(current, key = { it.file.absolutePath }) { item ->
                    Row(Modifier.fillMaxWidth().background(Color(0x88232635), RoundedCornerShape(9.dp)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (item.isDirectory) Icons.Default.Folder else Icons.Default.Extension, null, tint = LibraryAccent)
                        Spacer(Modifier.width(9.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = Color.White, fontSize = 13.sp)
                            Text("${if (item.enabled) "Активен" else "Отключён"} · ${formatBytes(item.sizeBytes)}",
                                color = LibraryMuted, fontSize = 10.sp)
                        }
                        if (tab == "Моды" && !item.isDirectory) {
                            Switch(checked = item.enabled, onCheckedChange = { enabled ->
                                scope.launch {
                                    try { mods = repository.setModEnabled(item, enabled) }
                                    catch (e: Exception) { error = e.message }
                                }
                            })
                        }
                    }
                }
            }
            Text("Импорт копирует выбранный файл из памяти устройства в папку приложения. Совместимость проверяй по версии Minecraft и загрузчику.",
                color = LibraryMuted, fontSize = 10.sp)
        }
    }
}

@Composable
fun SettingsScreen(repository: LauncherDataRepository) {
    var settings by remember { mutableStateOf(LauncherSettings()) }
    var saved by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(repository) { settings = repository.settings() }
    Column(Modifier.fillMaxSize().background(LibraryPanel, RoundedCornerShape(18.dp))
        .border(1.dp, Color(0x55474A59), RoundedCornerShape(18.dp)).padding(20.dp)) {
        Text("Настройки", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("Параметры сохраняются на устройстве", color = LibraryMuted, fontSize = 12.sp)
        Spacer(Modifier.height(15.dp))
        Text("ОПЕРАТИВНАЯ ПАМЯТЬ · ${settings.ramMb} МБ", color = Color.White, fontSize = 13.sp)
        Slider(value = settings.ramMb.toFloat(), onValueChange = { settings = settings.copy(ramMb = it.toInt()) },
            valueRange = 512f..8192f, steps = 14)
        Text("Выбирай значение с учётом свободной памяти телефона.", color = LibraryMuted, fontSize = 10.sp)
        Spacer(Modifier.height(8.dp))
        SettingChoice("Рендерер", settings.renderer, listOf("Авто", "GL4ES", "VirGL", "Zink")) {
            settings = settings.copy(renderer = it)
        }
        SettingChoice("Графика", settings.graphics, listOf("Быстрая", "Красивая")) {
            settings = settings.copy(graphics = it)
        }
        Text("ДАЛЬНОСТЬ ПРОРИСОВКИ · ${settings.renderDistance}", color = Color.White, fontSize = 13.sp)
        Slider(value = settings.renderDistance.toFloat(), onValueChange = { settings = settings.copy(renderDistance = it.toInt()) },
            valueRange = 2f..24f, steps = 21)
        SettingChoice("Язык", settings.language, listOf("Русский")) {
            settings = settings.copy(language = it)
        }
        Text("Дополнительные переводы интерфейса ещё не подключены.", color = LibraryMuted, fontSize = 10.sp)
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (saved) Text("Сохранено", color = Color(0xFF9FE0B0), fontSize = 12.sp)
            Spacer(Modifier.weight(1f))
            Button(onClick = { scope.launch { repository.saveSettings(settings); saved = true } },
                colors = ButtonDefaults.buttonColors(containerColor = LibraryAccent)) {
                Icon(Icons.Default.Save, null); Spacer(Modifier.width(7.dp)); Text("Сохранить")
            }
        }
        Text("Настройки RAM и рендерера пока сохраняются как параметры профиля лаунчера, но ещё не передаются игровому процессу.",
            color = LibraryMuted, fontSize = 10.sp)
    }
}

@Composable
private fun SettingChoice(title: String, value: String, options: List<String>, onChoose: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color.White, modifier = Modifier.weight(1f), fontSize = 13.sp)
        Box {
            OutlinedButton(onClick = { expanded = true }) { Text(value); Icon(Icons.Default.ExpandMore, null) }
            DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                options.forEach { option -> DropdownMenuItem(text = { Text(option) }, onClick = {
                    onChoose(option); expanded = false
                }) }
            }
        }
    }
}

@Composable
private fun LibraryFileRow(item: LocalGameItem) {
    Row(Modifier.fillMaxWidth().background(Color(0x88232635), RoundedCornerShape(8.dp)).padding(9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(if (item.isDirectory) Icons.Default.Folder else Icons.Default.Archive, null, tint = LibraryAccent)
        Spacer(Modifier.width(8.dp))
        Column {
            Text(item.name, color = Color.White, fontSize = 12.sp)
            Text(formatBytes(item.sizeBytes), color = LibraryMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun EmptyLibrary(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Color.White, fontSize = 14.sp)
        Text(subtitle, color = LibraryMuted, fontSize = 11.sp)
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824 -> "${bytes / 1_073_741_824} ГБ"
    bytes >= 1_048_576 -> "${bytes / 1_048_576} МБ"
    bytes >= 1024 -> "${bytes / 1024} КБ"
    else -> "$bytes Б"
}
