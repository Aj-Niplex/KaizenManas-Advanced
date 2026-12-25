package me.rerere.rikkahub.ui.pages.setting

import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.AiMagic
import me.rerere.hugeicons.stroke.GlobalSearch
import me.rerere.hugeicons.stroke.Layers01
import me.rerere.hugeicons.stroke.SmartPhone01
import me.rerere.rikkahub.data.datastore.SettingsStore
import me.rerere.rikkahub.phoneuse.PhoneUseManager
import me.rerere.rikkahub.ui.components.nav.BackButton
import me.rerere.rikkahub.ui.components.ui.CardGroup
import me.rerere.rikkahub.ui.components.ui.CardGroupIcon
import me.rerere.rikkahub.ui.components.ui.KawaiiSwitch
import me.rerere.rikkahub.ui.theme.CustomColors
import me.rerere.rikkahub.ui.theme.KawaiiAmoledTokens
import me.rerere.rikkahub.utils.openUrl
import me.rerere.rikkahub.utils.plus
import org.koin.compose.koinInject

private const val LEMUR_PACKAGE = "com.lemurbrowser.exts"

@Composable
fun SettingAutomationPage() {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val settingsStore: SettingsStore = koinInject()
    val phoneUseManager: PhoneUseManager = koinInject()

    val settings by settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = null)
    val phoneController by phoneUseManager.controller.collectAsStateWithLifecycle()
    val isAccessibilityConnected = phoneController != null

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var isLemurInstalled by remember { mutableStateOf(isPackageInstalled(context, LEMUR_PACKAGE)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
                isLemurInstalled = isPackageInstalled(context, LEMUR_PACKAGE)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Scaffold(
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text("Browser & Automation") },
                navigationIcon = { BackButton() },
                scrollBehavior = scrollBehavior,
                colors = CustomColors.topBarColors,
            )
        },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = KawaiiAmoledTokens.BaseBlack,
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = innerPadding + PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item("permissions") {
                CardGroup(title = { Text("Device Permissions (1-Tap Setup)") }) {
                    item(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.onFailure {
                                Toast.makeText(context, "Open Settings → Accessibility → KaizenManas Phone Use", Toast.LENGTH_LONG).show()
                            }
                        },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.SmartPhone01,
                                containerColor = if (isAccessibilityConnected) {
                                    KawaiiAmoledTokens.MintMacaron.copy(alpha = 0.22f)
                                } else {
                                    KawaiiAmoledTokens.PeachButter.copy(alpha = 0.22f)
                                },
                                contentColor = if (isAccessibilityConnected) {
                                    KawaiiAmoledTokens.MintMacaron
                                } else {
                                    KawaiiAmoledTokens.PeachButter
                                },
                            )
                        },
                        headlineContent = { Text("KaizenManas Phone Use (Accessibility)") },
                        supportingContent = {
                            Text(
                                if (isAccessibilityConnected) {
                                    "Connected · Full screen inspection, tap, type & Lemur control ready"
                                } else {
                                    "Not enabled · Tap to open Accessibility settings and enable KaizenManas Phone Use"
                                }
                            )
                        },
                        trailingContent = {
                            Text(
                                text = if (isAccessibilityConnected) "ON" else "SETUP",
                                color = if (isAccessibilityConnected) KawaiiAmoledTokens.MintMacaron else KawaiiAmoledTokens.SakuraPink,
                            )
                        },
                    )
                    item(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                        Uri.parse("package:${context.packageName}"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            }.onFailure {
                                Toast.makeText(context, "Unable to open Display Over Other Apps settings", Toast.LENGTH_SHORT).show()
                            }
                        },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.Layers01,
                                containerColor = if (canDrawOverlays) {
                                    KawaiiAmoledTokens.SkyCloud.copy(alpha = 0.22f)
                                } else {
                                    KawaiiAmoledTokens.LavenderMist.copy(alpha = 0.22f)
                                },
                                contentColor = if (canDrawOverlays) {
                                    KawaiiAmoledTokens.SkyCloud
                                } else {
                                    KawaiiAmoledTokens.LavenderMist
                                },
                            )
                        },
                        headlineContent = { Text("Display Over Other Apps") },
                        supportingContent = {
                            Text(
                                if (canDrawOverlays) {
                                    "Granted · Floating chat & live Phone Use status pill enabled"
                                } else {
                                    "Optional · Tap to allow floating assistant & automation overlay"
                                }
                            )
                        },
                        trailingContent = {
                            Text(
                                text = if (canDrawOverlays) "ON" else "ALLOW",
                                color = if (canDrawOverlays) KawaiiAmoledTokens.SkyCloud else KawaiiAmoledTokens.LavenderMist,
                            )
                        },
                    )
                }
            }

            item("lemur") {
                CardGroup(title = { Text("Lemur Browser Control") }) {
                    item(
                        onClick = {
                            if (isLemurInstalled) {
                                val launch = context.packageManager.getLaunchIntentForPackage(LEMUR_PACKAGE)
                                if (launch != null) {
                                    context.startActivity(launch)
                                }
                            } else {
                                context.openUrl("https://play.google.com/store/apps/details?id=$LEMUR_PACKAGE")
                            }
                        },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.GlobalSearch,
                                containerColor = KawaiiAmoledTokens.LavenderMist.copy(alpha = 0.22f),
                                contentColor = KawaiiAmoledTokens.LavenderMist,
                            )
                        },
                        headlineContent = { Text("Lemur Browser ($LEMUR_PACKAGE)") },
                        supportingContent = {
                            Text(
                                when {
                                    isLemurInstalled && isAccessibilityConnected ->
                                        "Installed & ready · Agents can open URLs, inspect pages, click & type"
                                    isLemurInstalled ->
                                        "Installed · Enable Accessibility above for full click/type/inspect control"
                                    else ->
                                        "Not installed · Tap to get Lemur Browser with Chrome extensions support"
                                }
                            )
                        },
                        trailingContent = {
                            TextButton(
                                onClick = {
                                    if (isLemurInstalled) {
                                        context.packageManager.getLaunchIntentForPackage(LEMUR_PACKAGE)?.let {
                                            context.startActivity(it)
                                        }
                                    } else {
                                        context.openUrl("https://play.google.com/store/apps/details?id=$LEMUR_PACKAGE")
                                    }
                                }
                            ) {
                                Text(
                                    text = if (isLemurInstalled) "Open" else "Install",
                                    color = KawaiiAmoledTokens.LavenderMist,
                                )
                            }
                        },
                    )
                }
            }

            item("execution") {
                val currentAutoApprove = settings?.autoApproveTools ?: false
                CardGroup(title = { Text("Agent Tool Execution") }) {
                    item(
                        onClick = {
                            scope.launch {
                                settingsStore.update { it.copy(autoApproveTools = !it.autoApproveTools) }
                            }
                        },
                        leadingContent = {
                            CardGroupIcon(
                                icon = HugeIcons.AiMagic,
                                containerColor = KawaiiAmoledTokens.SakuraPink.copy(alpha = 0.22f),
                                contentColor = KawaiiAmoledTokens.SakuraPink,
                            )
                        },
                        headlineContent = { Text("Auto-Approve Routine Tools") },
                        supportingContent = {
                            Text("Skip confirmation popups for routine terminal, file & browser tool calls")
                        },
                        trailingContent = {
                            KawaiiSwitch(
                                checked = currentAutoApprove,
                                onCheckedChange = { enabled ->
                                    scope.launch {
                                        settingsStore.update { it.copy(autoApproveTools = enabled) }
                                    }
                                },
                                accentColor = KawaiiAmoledTokens.MintMacaron,
                            )
                        },
                    )
                }
            }
        }
    }
}

private fun isPackageInstalled(context: android.content.Context, packageName: String): Boolean {
    return runCatching {
        context.packageManager.getPackageInfo(packageName, PackageManager.GET_ACTIVITIES)
        true
    }.getOrDefault(false)
}
