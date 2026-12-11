package com.xworldhub.launcher.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xworldhub.launcher.data.LauncherLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LogsScreen(repository: LauncherLogRepository) {
    var content by remember { mutableStateOf("") }
    var revision by remember { mutableIntStateOf(0) }
    LaunchedEffect(repository, revision) {
        content = withContext(Dispatchers.IO) { repository.readLatest() }
    }
    Column(Modifier.fillMaxSize().background(Color(0xD90B0C16), RoundedCornerShape(18.dp))
        .border(1.dp, Color(0x55474A59), RoundedCornerShape(18.dp)).padding(18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Журналы и диагностика", color = Color.White, fontSize = 24.sp)
                Text("Локальный журнал ошибок XworldHub", color = Color(0xFFAAA8B8), fontSize = 12.sp)
            }
            Row {
                IconButton(onClick = { revision++ }) {
                    Icon(Icons.Default.Refresh, "Обновить", tint = Color.White)
                }
                IconButton(onClick = {
                    repository.clear()
                    revision++
                }) {
                    Icon(Icons.Default.DeleteOutline, "Очистить", tint = Color(0xFFFF8B8B))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            content.ifBlank { "Журнал пока пуст." },
            color = Color(0xFFD8D6E0),
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.fillMaxSize().background(Color(0xAA090A10), RoundedCornerShape(9.dp))
                .verticalScroll(rememberScrollState()).padding(12.dp)
        )
    }
}
