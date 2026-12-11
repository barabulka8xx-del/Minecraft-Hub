package com.xworldhub.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xworldhub.launcher.data.MinecraftVersion
import com.xworldhub.launcher.data.MojangVersionRepository
import com.xworldhub.launcher.data.MinecraftInstaller
import com.xworldhub.launcher.data.InstallProgress
import com.xworldhub.launcher.data.VersionDownloadProgress
import kotlinx.coroutines.launch

private val VersionAccent = Color(0xFF9B55FF)
private val VersionPanel = Color(0xD90B0C16)
private val VersionMuted = Color(0xFFAAA8B8)

@Composable
fun VersionsScreen(
    repository: MojangVersionRepository,
    installer: MinecraftInstaller,
    onInstalled: (String) -> Unit,
    onRemoved: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var versions by remember { mutableStateOf<List<MinecraftVersion>>(emptyList()) }
    var installed by remember { mutableStateOf<Set<String>>(emptySet()) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Все") }
    var loading by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var progress by remember { mutableStateOf(VersionDownloadProgress(0, 0)) }
    var message by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var installProgress by remember { mutableStateOf(InstallProgress("", 0, 0)) }

    fun refresh() {
        scope.launch {
            loading = true
            error = null
            try {
                versions = repository.fetchVersions()
                installed = repository.installedVersions().filter { it.hasClient && it.hasMetadata }
                    .map { it.id }.toSet()
            } catch (failure: Exception) {
                error = failure.message ?: "Не удалось получить каталог Mojang"
            } finally {
                loading = false
            }
        }
    }

    LaunchedEffect(repository) { refresh() }

    val filtered = versions.filter { version ->
        val matchesQuery = version.id.contains(query.trim(), ignoreCase = true)
        val matchesType = when (filter) {
            "Релизы" -> version.type == "release"
            "Снапшоты" -> version.type == "snapshot"
            "Beta" -> version.type == "old_beta"
            "Alpha" -> version.type == "old_alpha"
            else -> true
        }
        matchesQuery && matchesType
    }

    Column(
        modifier = Modifier.fillMaxSize().background(VersionPanel, RoundedCornerShape(18.dp))
            .border(1.dp, Color(0x55474A59), RoundedCornerShape(18.dp)).padding(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Менеджер версий", color = Color.White, fontSize = 25.sp)
                Text("Официальный каталог Mojang", color = VersionMuted, fontSize = 12.sp)
            }
            IconButton(onClick = { refresh() }, enabled = !loading && downloading == null) {
                Icon(Icons.Default.Refresh, "Обновить каталог", tint = Color.White)
            }
        }
        Spacer(Modifier.height(12.dp))
        BasicTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 14.sp),
            modifier = Modifier.fillMaxWidth().background(Color(0xAA202130), RoundedCornerShape(10.dp))
                .padding(horizontal = 13.dp, vertical = 12.dp),
            decorationBox = { inner ->
                if (query.isEmpty()) Text("Поиск версии, например 1.20.4", color = VersionMuted, fontSize = 14.sp)
                inner()
            }
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Все", "Релизы", "Снапшоты", "Beta", "Alpha").forEach { option ->
                FilterChip(
                    selected = filter == option,
                    onClick = { filter = option },
                    label = { Text(option, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = VersionAccent.copy(alpha = 0.35f),
                        selectedLabelColor = Color.White,
                        labelColor = VersionMuted
                    )
                )
            }
        }
        if (loading) {
            LinearProgressIndicator(Modifier.fillMaxWidth(), color = VersionAccent)
            Text("Получаем список версий…", color = VersionMuted, fontSize = 12.sp)
        }
        error?.let {
            Text(it, color = Color(0xFFFF8B8B), fontSize = 12.sp)
            TextButton(onClick = { refresh() }) { Text("Повторить") }
        }
        message?.let { Text(it, color = Color(0xFF9FE0B0), fontSize = 12.sp) }
        if (downloading != null) {
            Text("Установка Minecraft $downloading · ${installProgress.phase.ifBlank { "Клиентский JAR" }}", color = Color.White, fontSize = 13.sp)
            LinearProgressIndicator(
                progress = { if (installProgress.phase.isNotBlank()) installProgress.fraction.coerceIn(0f, 1f) else progress.fraction.coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth(),
                color = VersionAccent
            )
            Text(
                if (installProgress.phase.isNotBlank()) "${installProgress.completed} / ${installProgress.total} файлов"
                else if (progress.total > 0) "${progress.downloaded / 1_048_576} / ${progress.total / 1_048_576} МБ"
                else "Загружено ${progress.downloaded / 1_048_576} МБ",
                color = VersionMuted,
                fontSize = 11.sp
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(filtered, key = { it.id }) { version ->
                val isInstalled = version.id in installed
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .background(Color(0x88232635), RoundedCornerShape(10.dp))
                        .clickable(enabled = !isInstalled && downloading == null) {
                            downloading = version.id
                            progress = VersionDownloadProgress(0, 0)
                            message = null
                            error = null
                            scope.launch {
                                try {
                                    repository.downloadClient(version) { progress = it }
                                    installProgress = InstallProgress("Подготовка", 0, 0)
                                    val report = installer.installLibrariesAndAssets(version.id) { installProgress = it }
                                    installed = installed + version.id
                                    message = "Загружены библиотеки: ${report.librariesDownloaded}, ресурсов: ${report.assetsDownloaded}. Для запуска ещё нужен совместимый Java runtime и настройка нативных библиотек."
                                    onInstalled(version.id)
                                } catch (failure: Exception) {
                                    error = failure.message ?: "Ошибка загрузки"
                                } finally {
                                    downloading = null
                                }
                            }
                        }
                        .padding(horizontal = 13.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(version.id, color = Color.White, fontSize = 15.sp)
                        Text(
                            when (version.type) {
                                "release" -> "Релиз"
                                "snapshot" -> "Снапшот"
                                "old_beta" -> "Beta"
                                "old_alpha" -> "Alpha"
                                else -> version.type
                            } + "  •  " + version.releaseTime.take(10),
                            color = VersionMuted,
                            fontSize = 10.sp
                        )
                    }
                    if (isInstalled) {
                        Text("Установлена", color = Color(0xFF9FE0B0), fontSize = 11.sp)
                        IconButton(onClick = {
                            scope.launch {
                                try {
                                    repository.deleteVersion(version.id)
                                    installed = installed - version.id
                                    onRemoved(version.id)
                                    message = "Файлы версии ${version.id} удалены. Общие библиотеки и ресурсы сохранены."
                                } catch (failure: Exception) {
                                    error = failure.message
                                }
                            }
                        }, enabled = downloading == null) {
                            Icon(Icons.Default.DeleteOutline, "Удалить версию", tint = Color(0xFFFF8B8B))
                        }
                    } else {
                        Icon(Icons.Default.CloudDownload, null, tint = VersionAccent)
                    }
                }
            }
        }
        Text(
            "Важно: загрузка клиента — ещё не полная установка. Перед запуском нужны библиотеки, игровые assets и совместимый Java runtime.",
            color = VersionMuted,
            fontSize = 10.sp
        )
    }
}
