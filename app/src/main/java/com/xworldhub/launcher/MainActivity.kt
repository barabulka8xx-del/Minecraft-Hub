package com.xworldhub.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xworldhub.launcher.data.MojangVersionRepository
import com.xworldhub.launcher.data.LauncherDataRepository
import com.xworldhub.launcher.data.MinecraftInstaller
import com.xworldhub.launcher.data.LauncherLogRepository
import com.xworldhub.launcher.data.ModrinthRepository
import com.xworldhub.launcher.ui.VersionsScreen
import com.xworldhub.launcher.ui.ProfilesScreen
import com.xworldhub.launcher.ui.WorldsScreen
import com.xworldhub.launcher.ui.ModsScreen
import com.xworldhub.launcher.ui.SettingsScreen
import com.xworldhub.launcher.ui.LogsScreen

private val Accent = Color(0xFF9B55FF)
private val AccentDark = Color(0xFF5120A0)
private val TextMuted = Color(0xFFAAA8B8)
private val Panel = Color(0xD90B0C16)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val repository = MojangVersionRepository(applicationContext)
        val dataRepository = LauncherDataRepository(applicationContext)
        val installer = MinecraftInstaller(applicationContext)
        val modrinthRepository = ModrinthRepository(applicationContext)
        val logRepository = LauncherLogRepository(applicationContext)
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            logRepository.write("Uncaught exception on ${thread.name}", throwable)
            previousHandler?.uncaughtException(thread, throwable)
        }
        logRepository.write("XworldHub started")
        setContent { XworldHubApp(repository, dataRepository, installer, logRepository, modrinthRepository) }
    }
}

@Composable
fun XworldHubApp(repository: MojangVersionRepository, dataRepository: LauncherDataRepository, installer: MinecraftInstaller, logRepository: LauncherLogRepository, modrinthRepository: ModrinthRepository) {
    var currentPage by remember { mutableStateOf("Главная") }
    var showLogin by remember { mutableStateOf(false) }
    var selectedVersion by remember { mutableStateOf<String?>(null) }
    var installedVersions by remember { mutableStateOf(emptyList<String>()) }

    LaunchedEffect(repository) {
        installedVersions = repository.installedVersions()
            .filter { it.hasClient && it.hasMetadata }.map { it.id }
        if (selectedVersion == null) selectedVersion = installedVersions.firstOrNull()
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Accent,
            background = Color(0xFF090A12),
            surface = Color(0xFF151522)
        )
    ) {
        Box(Modifier.fillMaxSize().background(
            Brush.linearGradient(listOf(Color(0xFF29213E), Color(0xFF171526), Color(0xFF080A11)))
        )) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.48f)))
            Column(Modifier.fillMaxSize()) {
                Header()
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    Sidebar(selected = currentPage, onSelect = {
                        currentPage = it
                        showLogin = false
                    })
                    Box(
                        Modifier.weight(1f).fillMaxHeight().padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            showLogin -> LoginScreen(onBack = { showLogin = false })
                            currentPage == "Главная" -> HomeScreen(
                                isAuthorized = false,
                                onAuthorize = { showLogin = true }
                            )
                            currentPage == "Профили" -> ProfilesScreen(dataRepository, selectedVersion, installedVersions) { selectedVersion = it }
                            currentPage == "Миры" -> WorldsScreen(dataRepository)
                            currentPage == "Моды" -> ModsScreen(dataRepository, modrinthRepository, selectedVersion)
                            currentPage == "Настройки" -> SettingsScreen(dataRepository)
                            currentPage == "Журналы" -> LogsScreen(logRepository)
                            currentPage == "Версии" -> VersionsScreen(
                                repository = repository,
                                installer = installer,
                                onInstalled = { id ->
                                    installedVersions = (installedVersions + id).distinct()
                                    selectedVersion = id
                                },
                                onRemoved = { id ->
                                    installedVersions = installedVersions - id
                                    if (selectedVersion == id) selectedVersion = installedVersions.firstOrNull()
                                }
                            )
                            else -> SectionScreen(currentPage)
                        }
                    }
                }
                VersionBar(
                    selectedVersion = selectedVersion,
                    versions = installedVersions,
                    onSelect = { selectedVersion = it }
                )
            }
        }
    }
}

@Composable
private fun Header() {
    Row(
        Modifier.fillMaxWidth().height(65.dp).background(Color(0xCC080912))
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).background(
                Brush.linearGradient(listOf(Color(0xFF8B42ED), Color(0xFF412080))),
                RoundedCornerShape(12.dp)
            ),
            contentAlignment = Alignment.Center
        ) { Text("X", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Black) }
        Spacer(Modifier.width(12.dp))
        Column {
            Text("XworldHub", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
            Text("MINECRAFT JAVA LAUNCHER", color = TextMuted, fontSize = 9.sp, letterSpacing = 1.5.sp)
        }
        Spacer(Modifier.weight(1f))
        Icon(Icons.Default.NotificationsNone, "Уведомления", tint = TextMuted, modifier = Modifier.size(25.dp))
        Spacer(Modifier.width(22.dp))
        Icon(Icons.Default.Settings, "Настройки", tint = TextMuted, modifier = Modifier.size(25.dp))
    }
}

@Composable
private fun Sidebar(selected: String, onSelect: (String) -> Unit) {
    val items = listOf(
        "Главная" to Icons.Default.Home,
        "Профили" to Icons.Default.Person,
        "Миры" to Icons.Default.Public,
        "Моды" to Icons.Default.Extension,
        "Версии" to Icons.Default.ViewInAr,
        "Настройки" to Icons.Default.Settings,
        "Журналы" to Icons.Default.Terminal
    )
    Column(
        Modifier.width(175.dp).fillMaxHeight().background(Color(0xD9080912)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { (name, icon) ->
            val active = selected == name
            Row(
                Modifier.fillMaxWidth().background(
                    if (active) AccentDark.copy(alpha = 0.85f) else Color.Transparent,
                    RoundedCornerShape(12.dp)
                ).border(
                    if (active) 1.dp else 0.dp,
                    if (active) Accent else Color.Transparent,
                    RoundedCornerShape(12.dp)
                ).clickable { onSelect(name) }.padding(horizontal = 12.dp, vertical = 13.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(icon, name, tint = if (active) Color.White else TextMuted, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(11.dp))
                Text(name, color = if (active) Color.White else TextMuted, fontSize = 14.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
private fun HomeScreen(isAuthorized: Boolean, onAuthorize: () -> Unit) {
    Column(horizontalAlignment = Alignment.Start, verticalArrangement = Arrangement.Center) {
        Text("Твой мир.", color = Color.White, fontSize = 43.sp, fontWeight = FontWeight.Black)
        Text("Твои правила.", color = Color(0xFFB66AFF), fontSize = 43.sp, fontWeight = FontWeight.Black)
        Spacer(Modifier.height(12.dp))
        Text("Твори. Исследуй. Создавай собственную историю.", color = Color(0xFFD0CDDA), fontSize = 15.sp)
        Spacer(Modifier.height(28.dp))
        Button(
            onClick = onAuthorize,
            colors = ButtonDefaults.buttonColors(containerColor = AccentDark),
            shape = RoundedCornerShape(15.dp),
            contentPadding = PaddingValues(horizontal = 30.dp, vertical = 15.dp)
        ) {
            Icon(if (isAuthorized) Icons.Default.PlayArrow else Icons.Default.Login, null)
            Spacer(Modifier.width(10.dp))
            Text(if (isAuthorized) "Играть" else "Авторизоваться", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LoginScreen(onBack: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Icon(Icons.Default.AccountCircle, null, tint = Accent, modifier = Modifier.size(65.dp))
        Spacer(Modifier.height(15.dp))
        Text("Авторизация", color = Color.White, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text("Войди через Microsoft, чтобы играть\nв Minecraft Java Edition.",
            color = TextMuted, fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Button(onClick = { }, enabled = false, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1769AA))) {
            Icon(Icons.Default.AccountCircle, null)
            Spacer(Modifier.width(9.dp))
            Text("Microsoft OAuth не настроен")
        }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onBack) { Text("Назад", color = TextMuted) }
        Text("Microsoft OAuth ещё не подключён.", color = TextMuted, fontSize = 11.sp)
    }
}

@Composable
private fun VersionBar(selectedVersion: String?, versions: List<String>, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(70.dp)
            .background(Panel, RoundedCornerShape(15.dp))
            .border(1.dp, Color(0x55474A59), RoundedCornerShape(15.dp)).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text("ВЕРСИЯ ИГРЫ", color = TextMuted, fontSize = 10.sp, letterSpacing = 1.sp)
            Box {
                Row(Modifier.clickable { if (versions.isNotEmpty()) expanded = true },
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(selectedVersion ?: "Нет установленных версий", color = Color.White,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold)
                    if (versions.isNotEmpty()) Icon(Icons.Default.ExpandMore, null, tint = Color.White)
                }
                DropdownMenu(expanded, onDismissRequest = { expanded = false }) {
                    versions.forEach { version ->
                        DropdownMenuItem(text = { Text(version) }, onClick = {
                            onSelect(version); expanded = false
                        })
                    }
                }
            }
        }
        Spacer(Modifier.weight(1f))
        Text("XworldHub", color = Color(0xFF777487), fontSize = 12.sp)
    }
}

@Composable
private fun SectionScreen(section: String) {
    Column(
        Modifier.fillMaxSize().background(Panel, RoundedCornerShape(18.dp)).padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(section, color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        Text(
            "Этот модуль ещё не подключён к игровым данным. Здесь не показываются фиктивные элементы управления.",
            color = TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center
        )
    }
}
