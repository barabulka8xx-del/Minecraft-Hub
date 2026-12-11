package com.xworldhub.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xworldhub.launcher.data.ModrinthProject
import com.xworldhub.launcher.data.ModrinthRepository
import kotlinx.coroutines.launch

@Composable
fun ModrinthCatalogScreen(repository: ModrinthRepository, selectedVersion: String?) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var projects by remember { mutableStateOf(emptyList<ModrinthProject>()) }
    var loader by remember { mutableStateOf("fabric") }
    var projectType by remember { mutableStateOf("Моды") }
    var expanded by remember { mutableStateOf(false) }
    var searching by remember { mutableStateOf(false) }
    var downloading by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            listOf("Моды", "Модпаки").forEach { type ->
                FilterChip(selected = projectType == type, onClick = { projectType = type; projects = emptyList() },
                    label = { Text(type) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                modifier = Modifier.weight(1f),
                label = { Text("Найти мод на Modrinth") }
            )
            Spacer(Modifier.width(8.dp))
            Button(enabled = !searching && query.isNotBlank(), onClick = {
                searching = true; error = null; status = null
                scope.launch {
                    try { projects = if (projectType == "Модпаки") repository.searchModpacks(query) else repository.searchMods(query) }
                    catch (e: Exception) { error = e.message }
                    finally { searching = false }
                }
            }) { Text("Поиск") }
        }
        Spacer(Modifier.height(7.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Minecraft: ${selectedVersion ?: "не выбрана"}", color = Color(0xFFAAA8B8), fontSize = 11.sp)
            Spacer(Modifier.weight(1f))
            if (projectType == "Моды") {
                Box {
                    TextButton(onClick = { expanded = true }) { Text("Загрузчик: ${loader.uppercase()}") }
                    DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                        listOf("fabric", "forge", "neoforge", "quilt").forEach { item ->
                            DropdownMenuItem(text = { Text(item.uppercase()) }, onClick = { loader = item; expanded = false })
                        }
                    }
                }
            }
        }
        if (searching) LinearProgressIndicator(Modifier.fillMaxWidth())
        error?.let { Text(it, color = Color(0xFFFF8B8B), fontSize = 11.sp) }
        status?.let { Text(it, color = Color(0xFF9FE0B0), fontSize = 11.sp) }
        if (projects.isEmpty() && !searching) {
            Text("Ищи моды в каталоге Modrinth. Для скачивания выбери установленную версию Minecraft и загрузчик.",
                color = Color(0xFFAAA8B8), fontSize = 12.sp, modifier = Modifier.padding(vertical = 12.dp))
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            items(projects, key = { it.id }) { project ->
                Row(Modifier.fillMaxWidth().background(Color(0x88232635), RoundedCornerShape(9.dp)).padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(project.title, color = Color.White, fontSize = 13.sp)
                        Text(project.description, color = Color(0xFFAAA8B8), fontSize = 10.sp, maxLines = 2)
                        Text("${project.downloads} загрузок", color = Color(0xFF8F8B9F), fontSize = 9.sp)
                    }
                    Button(enabled = downloading == null && selectedVersion != null,
                        onClick = {
                            downloading = project.id; error = null; status = null
                            scope.launch {
                                try {
                                    if (projectType == "Модпаки") {
                                        val folder = repository.downloadModpack(project, selectedVersion.orEmpty())
                                        status = "Сборка загружена в ${folder.name}. Её файлы пока не подключены к игровому профилю автоматически."
                                    } else {
                                        val result = repository.downloadLatestCompatible(project, selectedVersion.orEmpty(), loader)
                                        status = "Скачан ${result.file.name} (${result.versionName})"
                                    }
                                } catch (e: Exception) { error = e.message }
                                finally { downloading = null }
                            }
                        }) {
                        Icon(Icons.Default.CloudDownload, null)
                        if (downloading == project.id) Text("…")
                    }
                }
            }
        }
        Text("Каталог Modrinth. Моды устанавливаются в общую папку mods; .mrpack сохраняется отдельно и требует привязки к профилю перед запуском.",
            color = Color(0xFFAAA8B8), fontSize = 10.sp)
    }
}
