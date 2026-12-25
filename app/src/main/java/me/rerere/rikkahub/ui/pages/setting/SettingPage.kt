package me.rerere.rikkahub.ui.pages.setting

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import me.rerere.hugeicons.stroke.Download04
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.FolderOpen
import me.rerere.hugeicons.stroke.Github
import me.rerere.rikkahub.BuildConfig
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.data.model.sharedStorageRoot
import me.rerere.rikkahub.service.KaizenUpdateWindowManager
import okhttp3.OkHttpClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiMagic
import me.rerere.hugeicons.stroke.Alert01
import me.rerere.hugeicons.stroke.Book01
import me.rerere.hugeicons.stroke.Book03
import me.rerere.hugeicons.stroke.Bookshelf01
import me.rerere.hugeicons.stroke.Brain02
import me.rerere.hugeicons.stroke.Clapping01
import me.rerere.hugeicons.stroke.Database02
import me.rerere.hugeicons.stroke.GlobalSearch
import me.rerere.hugeicons.stroke.Image02
import me.rerere.hugeicons.stroke.ImageUpload
import me.rerere.hugeicons.stroke.InLove
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.LookTop
import me.rerere.hugeicons.stroke.McpServer
import me.rerere.hugeicons.stroke.Megaphone01
import me.rerere.hugeicons.stroke.Moon02
import me.rerere.hugeicons.stroke.Package
import me.rerere.hugeicons.stroke.ServerStack01
import me.rerere.hugeicons.stroke.Rocket01
import me.rerere.hugeicons.stroke.Settings03
import me.rerere.hugeicons.stroke.Share04
import me.rerere.hugeicons.stroke.SmartPhone01
import me.rerere.hugeicons.stroke.Sun01
import me.rerere.hugeicons.stroke.WavingHand01
import me.rerere.rikkahub.R
import me.rerere.rikkahub.Screen
import me.rerere.rikkahub.data.datastore.isNotConfigured
import me.rerere.rikkahub.data.files.FilesManager
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.hugeicons.stroke.Cancel01
import me.rerere.hugeicons.stroke.Internet
import me.rerere.hugeicons.stroke.PaintBoard
import me.rerere.hugeicons.stroke.Search01
import me.rerere.rikkahub.ui.components.ui.KawaiiGlassTextField
import me.rerere.rikkahub.ui.theme.KawaiiAmoledTokens
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceButtons
import me.rerere.rikkahub.ui.components.ui.ConnectedChoiceLabel
import me.rerere.rikkahub.ui.components.ui.permission.LocalNetworkPermissionCard
import me.rerere.rikkahub.ui.components.ui.permission.NotificationPermissionCard
import me.rerere.rikkahub.ui.components.ui.permission.rememberLocalNetworkPermissionState
import me.rerere.rikkahub.ui.components.ui.permission.rememberNotificationPermissionState
import me.rerere.rikkahub.ui.context.LocalNavController
import me.rerere.rikkahub.ui.hooks.rememberColorMode
import me.rerere.rikkahub.ui.theme.ColorMode
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.utils.openUrl
import me.rerere.rikkahub.utils.plus
import org.koin.androidx.compose.koinViewModel
import org.koin.compose.koinInject

@Composable
fun SettingPage(vm: SettingVM = koinViewModel()) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val navController = LocalNavController.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val launchCount by vm.launchCount.collectAsStateWithLifecycle()
    val filesManager: FilesManager = koinInject()
    val settingsStore: SettingsStore = koinInject()
    val okHttpClient: OkHttpClient = koinInject()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val updateStatus by KaizenUpdateWindowManager.status.collectAsState()
    var checkingUpdate by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    fun matches(vararg terms: String): Boolean {
        val q = searchQuery.trim()
        if (q.isEmpty()) return true
        return terms.any { it.contains(q, ignoreCase = true) }
    }
    val localNetworkPermission = rememberLocalNetworkPermissionState()
    val notificationPermission = rememberNotificationPermissionState()

    val userVaultPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val resolved = uri.toObsidianStoragePath()
            if (resolved != null) {
                scope.launch { settingsStore.update { it.copy(userObsidianVaultPath = resolved) } }
                Toast.makeText(context, "User Obsidian Vault connected: $resolved", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Please select a folder from internal/shared storage", Toast.LENGTH_LONG).show()
            }
        }
    }

    val agentVaultPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val resolved = uri.toObsidianStoragePath()
            if (resolved != null) {
                scope.launch { settingsStore.update { it.copy(agentObsidianVaultPath = resolved) } }
                Toast.makeText(context, "Agent Obsidian Vault connected: $resolved", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Please select a folder from internal/shared storage", Toast.LENGTH_LONG).show()
            }
        }
    }



    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(text = stringResource(R.string.settings))
                },
                navigationIcon = {
                    BackButton()
                },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = androidx.compose.ui.graphics.Color(0xFF000000)
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                KawaiiGlassTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = {
                        Text(
                            text = "Search settings, browser, voice, obsidian, backup...",
                            color = KawaiiAmoledTokens.TextMuted,
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = HugeIcons.Search01,
                            contentDescription = "Search settings",
                            modifier = Modifier.size(18.dp),
                            tint = KawaiiAmoledTokens.LavenderMist,
                        )
                    },
                    trailingIcon = if (searchQuery.isNotBlank()) {
                        {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Cancel01,
                                    contentDescription = "Clear search",
                                    modifier = Modifier.size(16.dp),
                                    tint = KawaiiAmoledTokens.TextSecondary,
                                )
                            }
                        }
                    } else null,
                    accentColor = KawaiiAmoledTokens.LavenderMist,
                )
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
            if (settings.isNotConfigured()) {
                item {
                    ProviderConfigWarningCard(
                        onClick = { navController.navigate(Screen.QuickStart) }
                    )
                }
            }

            if (localNetworkPermission?.allRequiredPermissionsGranted == false) {
                item("localNetworkPermission") {
                    LocalNetworkPermissionCard(permissionState = localNetworkPermission)
                }
            }

            if (notificationPermission?.allRequiredPermissionsGranted == false) {
                item("notificationPermission") {
                    NotificationPermissionCard(permissionState = notificationPermission)
                }
            }

            if (matches("general", "color", "mode", "dark", "light", "preferences", "assistant", "agent", "swarm", "extensions", "automation", "browser", "lemur", "accessibility", "overlay", "theme", "kawaii", "ui", "chat", "font", "network", "proxy")) {
            item("generalSettings") {
                var colorMode by rememberColorMode()
                val containerColor = MaterialTheme.colorScheme.primaryContainer
                val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                CardGroup(
                    title = { Text(stringResource(R.string.setting_page_general_settings)) },
                ) {
                    if (matches("browser", "automation", "lemur", "accessibility", "phone use", "overlay", "auto approve", "tools")) {
                        item(
                            onClick = { navController.navigate(Screen.SettingAutomation) },
                            leadingContent = {
                                CardGroupIcon(
                                    HugeIcons.SmartPhone01,
                                    containerColor = KawaiiAmoledTokens.MintMacaron.copy(alpha = 0.22f),
                                    contentColor = KawaiiAmoledTokens.MintMacaron,
                                )
                            },
                            supportingContent = { Text("1-tap Accessibility, Overlay, Lemur Browser & Auto-Approve") },
                            headlineContent = { Text("Browser & Automation") },
                        )
                    }
                    if (matches("kawaii", "theme", "color", "palette", "glass", "appearance")) {
                        item(
                            onClick = { navController.navigate(Screen.SettingTheme) },
                            leadingContent = {
                                CardGroupIcon(
                                    HugeIcons.PaintBoard,
                                    containerColor = KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.22f),
                                    contentColor = KawaiiAmoledTokens.SakuraPink,
                                )
                            },
                            supportingContent = { Text("AMOLED Glass palettes, pastel accents & visual theme") },
                            headlineContent = { Text("Kawaii Theme Studio") },
                        )
                    }
                    if (matches("chat", "ui", "typography", "font", "layout", "markdown", "display")) {
                        item(
                            onClick = { navController.navigate(Screen.SettingPreferencesUI) },
                            leadingContent = {
                                CardGroupIcon(
                                    HugeIcons.Settings03,
                                    containerColor = KawaiiAmoledTokens.LavenderMist.copy(alpha = 0.22f),
                                    contentColor = KawaiiAmoledTokens.LavenderMist,
                                )
                            },
                            supportingContent = { Text("Chat layout, typography, streaming & message controls") },
                            headlineContent = { Text("Chat UI & Typography") },
                        )
                    }
                    if (matches("network", "proxy", "http", "socks", "dns", "connection")) {
                        item(
                            onClick = { navController.navigate(Screen.SettingPreferencesNetwork) },
                            leadingContent = {
                                CardGroupIcon(
                                    HugeIcons.Internet,
                                    containerColor = KawaiiAmoledTokens.SkyCloud.copy(alpha = 0.22f),
                                    contentColor = KawaiiAmoledTokens.SkyCloud,
                                )
                            },
                            supportingContent = { Text("Proxy, timeouts & custom network routing") },
                            headlineContent = { Text("Network & Proxy") },
                        )
                    }
                    formItem {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            CardGroupIcon(colorMode.icon(), containerColor = containerColor, contentColor = contentColor)
                            Text(stringResource(R.string.setting_page_color_mode))
                        }
                        ConnectedChoiceButtons(
                            options = ColorMode.entries,
                            selected = colorMode,
                            onSelect = {
                                colorMode = it
                                navController.navigate(Screen.Setting) {
                                    popUpTo(Screen.Setting) {
                                        inclusive = true
                                    }
                                }
                            },
                        ) { mode, selected ->
                            ConnectedChoiceLabel(
                                text = when (mode) {
                                    ColorMode.SYSTEM -> stringResource(R.string.setting_page_color_mode_system)
                                    ColorMode.LIGHT -> stringResource(R.string.setting_page_color_mode_light)
                                    ColorMode.DARK -> stringResource(R.string.setting_page_color_mode_dark)
                                },
                                selected = selected,
                                icon = mode.icon(),
                            )
                        }
                    }
                    item(
                        onClick = { navController.navigate(Screen.SettingPreferences) },
                        leadingContent = { CardGroupIcon(HugeIcons.Settings03, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_preferences_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_preferences)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Assistant) },
                        leadingContent = { CardGroupIcon(HugeIcons.LookTop, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_assistant_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_assistant)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Extensions) },
                        leadingContent = { CardGroupIcon(HugeIcons.Package, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_extensions_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_extensions)) },
                    )
                }
            }

            }
            if (matches("model", "default", "provider", "api", "search", "web", "tts", "stt", "voice", "speech", "media", "image", "mcp", "server", "secret", "vault", "key", "hotspot")) {
            item("modelServices") {
                val containerColor = MaterialTheme.colorScheme.tertiaryContainer
                val contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                CardGroup(
                    title = { Text(stringResource(R.string.setting_page_model_and_services)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.SettingModels) },
                        leadingContent = { CardGroupIcon(HugeIcons.AiMagic, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_default_model_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_default_model)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingProvider) },
                        leadingContent = { CardGroupIcon(HugeIcons.Brain02, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_providers_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_providers)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingSearch) },
                        leadingContent = { CardGroupIcon(HugeIcons.GlobalSearch, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_search_service_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_search_service)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingSpeech) },
                        leadingContent = { CardGroupIcon(HugeIcons.Megaphone01, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_tts_service_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_tts_service)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingMedia) },
                        leadingContent = { CardGroupIcon(HugeIcons.Image02, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_media_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_media)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingMcp) },
                        leadingContent = { CardGroupIcon(HugeIcons.McpServer, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_mcp_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_mcp)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingSecrets) },
                        leadingContent = { CardGroupIcon(HugeIcons.Key01, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text("Store and refresh API keys securely without sharing them with AI") },
                        headlineContent = { Text("API Key Vault") },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingWeb) },
                        leadingContent = { CardGroupIcon(HugeIcons.ServerStack01, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_web_server_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_web_server)) },
                    )
                }
            }

            }
            if (matches("obsidian", "vault", "user", "agent", "folder", "saf", "update", "trigger", "version", "release", "github")) {
            item("obsidianAndUpdates") {
                val containerColor = MaterialTheme.colorScheme.primaryContainer
                val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                CardGroup(
                    title = { Text("Obsidian Vaults & Updates") },
                ) {
                    item(
                        onClick = { userVaultPicker.launch(null) },
                        leadingContent = { CardGroupIcon(HugeIcons.FolderOpen, containerColor = Color(0xFF7C3AED), contentColor = Color.White) },
                        headlineContent = { Text("Connect User Obsidian Vault") },
                        supportingContent = {
                            Text(
                                settings.userObsidianVaultPath.ifBlank {
                                    "Not linked yet · Using internal vault (tap to pick folder)"
                                }
                            )
                        },
                        trailingContent = if (settings.userObsidianVaultPath.isNotBlank()) {
                            {
                                TextButton(onClick = {
                                    scope.launch { settingsStore.update { it.copy(userObsidianVaultPath = "") } }
                                    Toast.makeText(context, "Reset User Vault to internal default", Toast.LENGTH_SHORT).show()
                                }) {
                                    Text("Reset", color = Color(0xFF94949E))
                                }
                            }
                        } else null,
                    )
                    item(
                        onClick = { agentVaultPicker.launch(null) },
                        leadingContent = { CardGroupIcon(HugeIcons.Folder01, containerColor = Color(0xFF0284C7), contentColor = Color.White) },
                        headlineContent = { Text("Connect Agent Obsidian Vault") },
                        supportingContent = {
                            Text(
                                settings.agentObsidianVaultPath.ifBlank {
                                    "Not linked yet · Using internal PA vault (tap to pick folder)"
                                }
                            )
                        },
                        trailingContent = if (settings.agentObsidianVaultPath.isNotBlank()) {
                            {
                                TextButton(onClick = {
                                    scope.launch { settingsStore.update { it.copy(agentObsidianVaultPath = "") } }
                                    Toast.makeText(context, "Reset Agent Vault to internal default", Toast.LENGTH_SHORT).show()
                                }) {
                                    Text("Reset", color = Color(0xFF94949E))
                                }
                            }
                        } else null,
                    )
                    item(
                        onClick = {
                            if (checkingUpdate || updateStatus.isDownloading) return@item
                            checkingUpdate = true
                            scope.launch {
                                val res = KaizenUpdateWindowManager.checkForUpdate(okHttpClient)
                                checkingUpdate = false
                                if (res.hasUpdate && !res.apkDownloadUrl.isNullOrBlank()) {
                                    Toast.makeText(
                                        context,
                                        "Found ${res.latestVersion}! Downloading update...",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                    val ok = KaizenUpdateWindowManager.downloadAndTriggerInstall(context, okHttpClient)
                                    if (!ok) {
                                        Toast.makeText(context, "Download failed — opening GitHub Releases", Toast.LENGTH_SHORT).show()
                                        context.openUrl("https://github.com/Aj-Niplex/KaizenManas-Advanced/releases")
                                    }
                                } else {
                                    Toast.makeText(
                                        context,
                                        "Already on latest version (${BuildConfig.VERSION_NAME})",
                                        Toast.LENGTH_SHORT,
                                    ).show()
                                }
                            }
                        },
                        leadingContent = { CardGroupIcon(HugeIcons.Download04, containerColor = Color(0xFF10B981), contentColor = Color.White) },
                        headlineContent = { Text("Trigger Update") },
                        supportingContent = {
                            Text(
                                when {
                                    updateStatus.isDownloading -> "Downloading ${updateStatus.latestVersion ?: "update"} (${updateStatus.downloadProgress}%)..."
                                    checkingUpdate -> "Checking GitHub Releases..."
                                    updateStatus.hasUpdate -> "Update ${updateStatus.latestVersion} available — tap to install"
                                    else -> "Current: ${BuildConfig.VERSION_NAME} · Auto-checks 12 AM & 12 PM IST"
                                }
                            )
                        },
                    )
                }
            }

            }
            if (matches("data", "backup", "restore", "export", "import", "transfer", "storage", "files", "cache")) {
            item("dataSettings") {
                val storageState by produceState(-1 to 0L) {
                    value = filesManager.countChatFiles()
                }
                val containerColor = MaterialTheme.colorScheme.secondaryContainer
                val contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                CardGroup(
                    title = { Text(stringResource(R.string.setting_page_data_settings)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.Backup) },
                        leadingContent = { CardGroupIcon(HugeIcons.Database02, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_data_backup_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_data_backup)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.SettingFiles) },
                        leadingContent = { CardGroupIcon(HugeIcons.ImageUpload, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = {
                            if (storageState.first == -1) {
                                Text(stringResource(R.string.calculating))
                            } else {
                                Text(
                                    stringResource(
                                        R.string.setting_page_chat_storage_desc,
                                        storageState.first,
                                        storageState.second / 1024 / 1024.0
                                    )
                                )
                            }
                        },
                        headlineContent = { Text(stringResource(R.string.setting_page_chat_storage)) },
                    )
                }
            }

            }
            if (matches("about", "github", "quick start", "docs", "documentation", "logs", "request", "share", "version")) {
            item("aboutSettings") {
                val context = LocalContext.current
                val shareText = stringResource(R.string.setting_page_share_text)
                val share = stringResource(R.string.setting_page_share)
                val noShareApp = stringResource(R.string.setting_page_no_share_app)
                val containerColor = MaterialTheme.colorScheme.primaryContainer
                val contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                CardGroup(
                    title = { Text(stringResource(R.string.setting_page_about)) },
                ) {
                    item(
                        onClick = { navController.navigate(Screen.SettingAbout) },
                        leadingContent = { CardGroupIcon(HugeIcons.Clapping01, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_about_desc)) },
                        trailingContent = {
                            IconButton(
                                onClick = {
                                    context.openUrl("https://github.com/Aj-Niplex/KaizenManas-Advanced")
                                }
                            ) {
                                Icon(
                                    imageVector = HugeIcons.Github,
                                    contentDescription = "GitHub",
                                    tint = Color(0xFFF5F5F7),
                                )
                            }
                        },
                        headlineContent = { Text(stringResource(R.string.setting_page_about)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.QuickStart) },
                        leadingContent = { CardGroupIcon(HugeIcons.Rocket01, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_quick_start_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_quick_start)) },
                    )
                    item(
                        onClick = {
                            val docUrl = if (java.util.Locale.getDefault().language == "zh") {
                                "https://github.com/Aj-Niplex/KaizenManas-Advanced#readme"
                            } else {
                                "https://github.com/Aj-Niplex/KaizenManas-Advanced#readme"
                            }
                            context.openUrl(docUrl)
                        },
                        leadingContent = { CardGroupIcon(HugeIcons.Book01, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_documentation_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_documentation)) },
                    )
                    item(
                        onClick = { navController.navigate(Screen.Log) },
                        leadingContent = { CardGroupIcon(HugeIcons.Bookshelf01, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_request_logs_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_request_logs)) },
                    )
                    item(
                        onClick = {
                            val intent = Intent(Intent.ACTION_SEND)
                            intent.type = "text/plain"
                            intent.putExtra(Intent.EXTRA_TEXT, shareText)
                            try {
                                context.startActivity(Intent.createChooser(intent, share))
                            } catch (e: ActivityNotFoundException) {
                                Toast.makeText(context, noShareApp, Toast.LENGTH_SHORT).show()
                            }
                        },
                        leadingContent = { CardGroupIcon(HugeIcons.Share04, containerColor = containerColor, contentColor = contentColor) },
                        supportingContent = { Text(stringResource(R.string.setting_page_share_desc)) },
                        headlineContent = { Text(stringResource(R.string.setting_page_share)) },
                    )
                }
            }
            }
        }
        }
    }
}

private fun ColorMode.icon(): ImageVector = when (this) {
    ColorMode.SYSTEM -> HugeIcons.SmartPhone01
    ColorMode.LIGHT -> HugeIcons.Sun01
    ColorMode.DARK -> HugeIcons.Moon02
}

@Composable
private fun ProviderConfigWarningCard(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = Color(0xFF1A1112),
        contentColor = Color(0xFFF5F5F7),
        border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.28f)),
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .background(Color(0xFFEF4444).copy(alpha = 0.16f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = HugeIcons.Alert01,
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        tint = Color(0xFFF87171),
                    )
                }
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.setting_page_config_api_title),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                    Text(
                        text = stringResource(R.string.setting_page_config_api_desc),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            Button(
                onClick = onClick,
                modifier = Modifier.align(Alignment.End),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) {
                Text(stringResource(R.string.setting_page_config))
            }
        }
    }
}

private fun Uri.toObsidianStoragePath(): String? {
    if (authority != "com.android.externalstorage.documents") return null
    val documentId = runCatching { DocumentsContract.getTreeDocumentId(this) }.getOrNull() ?: return null
    val volume = documentId.substringBefore(':')
    val relative = documentId.substringAfter(':', "").trim('/')
    val base = when {
        volume.equals("primary", ignoreCase = true) -> sharedStorageRoot()
        volume.equals("home", ignoreCase = true) -> "${sharedStorageRoot()}/${Environment.DIRECTORY_DOCUMENTS}"
        volume.isNotBlank() -> "/storage/$volume"
        else -> return null
    }
    return if (relative.isEmpty()) base else "$base/$relative"
}
