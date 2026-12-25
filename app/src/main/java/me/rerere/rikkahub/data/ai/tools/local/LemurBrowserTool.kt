package me.rerere.rikkahub.data.ai.tools.local

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.phoneuse.PhoneKey
import me.rerere.rikkahub.phoneuse.PhoneUseManager
import me.rerere.rikkahub.ui.components.ui.AgentCursorBus

const val LEMUR_BROWSER_PACKAGE = "com.lemurbrowser.exts"
private val FALLBACK_BROWSER_PACKAGES = listOf(
    "com.android.chrome",
    "com.kiwibrowser.browser",
    "com.microsoft.emmx",
)

/**
 * Browser control tool targeting Lemur Browser (with Chrome extension support on Android)
 * paired with PhoneUse Accessibility automation and the live visual Agent Mouse Cursor.
 */
fun buildLemurBrowserTool(
    context: Context,
    phoneUseManager: PhoneUseManager,
    agentLabel: String = "Agent",
): Tool = Tool(
    name = "lemur_browser_control",
    description = "Control Lemur Browser (Chrome extensions supported on Android) to open URLs, open extensions, inspect page elements, click, type, or scroll with a live visual mouse cursor.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("action", buildJsonObject {
                    put("type", "string")
                    put(
                        "description",
                        "Action: check_status | open_url | open_extensions | inspect_page | click | type_text | scroll | back"
                    )
                })
                put("url", buildJsonObject {
                    put("type", "string")
                    put("description", "Target URL for open_url (e.g. https://github.com)")
                })
                put("x", buildJsonObject {
                    put("type", "number")
                    put("description", "X screen pixel coordinate for click/scroll")
                })
                put("y", buildJsonObject {
                    put("type", "number")
                    put("description", "Y screen pixel coordinate for click/scroll")
                })
                put("element_index", buildJsonObject {
                    put("type", "integer")
                    put("description", "Element index from inspect_page for click or type_text")
                })
                put("text", buildJsonObject {
                    put("type", "string")
                    put("description", "Text to type for type_text")
                })
                put("direction", buildJsonObject {
                    put("type", "string")
                    put("description", "Scroll direction: down | up (default down)")
                })
            },
            required = listOf("action"),
        )
    },
    needsApproval = { false },
    execute = { args ->
        val obj = args.jsonObject
        val action = obj["action"]?.jsonPrimitive?.contentOrNull?.trim()?.lowercase().orEmpty()
        val pm = context.packageManager
        val lemurInstalled = runCatching { pm.getPackageInfo(LEMUR_BROWSER_PACKAGE, 0); true }.getOrDefault(false)
        val activeBrowserPkg = when {
            lemurInstalled -> LEMUR_BROWSER_PACKAGE
            else -> FALLBACK_BROWSER_PACKAGES.firstOrNull { pkg ->
                runCatching { pm.getPackageInfo(pkg, 0); true }.getOrDefault(false)
            }
        }
        val controller = phoneUseManager.controller.value

        val resultText = when (action) {
            "check_status" -> {
                val memInfo = ActivityManager.MemoryInfo()
                (context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager)?.getMemoryInfo(memInfo)
                val totalRamGb = memInfo.totalMem / (1024.0 * 1024.0 * 1024.0)
                val cores = Runtime.getRuntime().availableProcessors()
                buildString {
                    appendLine("Lemur Browser installed: $lemurInstalled ($LEMUR_BROWSER_PACKAGE)")
                    appendLine("Active browser target: ${activeBrowserPkg ?: "none"}")
                    appendLine("Accessibility PhoneUse ready: ${controller != null}")
                    appendLine("Device specs: %.1f GB RAM, %d CPU cores (HiddenCloud ready: %s)".format(totalRamGb, cores, totalRamGb >= 4.0))
                    if (!lemurInstalled) {
                        appendLine("Tip: Install Lemur Browser from Play Store for full Chrome/Edge extension support on Android.")
                    }
                }
            }

            "open_url" -> {
                val url = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
                require(url.startsWith("http://") || url.startsWith("https://") || url.startsWith("chrome://")) {
                    "URL must start with http://, https://, or chrome://"
                }
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (activeBrowserPkg != null) setPackage(activeBrowserPkg)
                }
                context.startActivity(intent)
                "Opened $url in ${activeBrowserPkg ?: "default browser"}${if (!lemurInstalled) " (Lemur Browser not installed; used fallback)" else " (Lemur Browser)"}"
            }

            "open_extensions" -> {
                if (!lemurInstalled) {
                    "Lemur Browser ($LEMUR_BROWSER_PACKAGE) is not installed. Install Lemur Browser to access Chrome extensions on Android."
                } else {
                    val launch = pm.getLaunchIntentForPackage(LEMUR_BROWSER_PACKAGE)?.apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    } ?: Intent(Intent.ACTION_VIEW, Uri.parse("chrome://extensions")).apply {
                        setPackage(LEMUR_BROWSER_PACKAGE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(launch)
                    "Launched Lemur Browser for extension management."
                }
            }

            "inspect_page" -> {
                val ctrl = controller ?: return@Tool listOf(
                    UIMessagePart.Text("Accessibility PhoneUse service is not enabled. Enable KaizenManas Phone Use in Android Accessibility settings to inspect and control Lemur Browser.")
                )
                AgentCursorBus.hide()
                val screen = ctrl.captureScreen()
                buildString {
                    appendLine("App: ${screen.appLabel ?: screen.packageName} (${screen.width}x${screen.height})")
                    screen.elements.take(60).forEach { el ->
                        val cx = (el.left + el.right) / 2
                        val cy = (el.top + el.bottom) / 2
                        val flags = buildList {
                            if (el.clickable) add("click")
                            if (el.editable) add("edit")
                            if (el.scrollable) add("scroll")
                        }.joinToString(",")
                        appendLine("[${el.index}] (${cx},${cy}) [$flags] ${el.label.take(80)}")
                    }
                }
            }

            "click" -> {
                val ctrl = controller ?: return@Tool listOf(
                    UIMessagePart.Text("Accessibility PhoneUse service is not enabled.")
                )
                val elIdx = obj["element_index"]?.jsonPrimitive?.intOrNull
                val (tx, ty, targetDesc) = if (elIdx != null) {
                    val screen = ctrl.captureScreen()
                    val el = screen.elements.firstOrNull { it.index == elIdx }
                        ?: return@Tool listOf(UIMessagePart.Text("Element [$elIdx] not found on screen."))
                    Triple(((el.left + el.right) / 2f), ((el.top + el.bottom) / 2f), el.label.take(24).ifBlank { "#$elIdx" })
                } else {
                    val x = obj["x"]?.jsonPrimitive?.floatOrNull
                        ?: return@Tool listOf(UIMessagePart.Text("Provide element_index or (x, y) coordinates."))
                    val y = obj["y"]?.jsonPrimitive?.floatOrNull
                        ?: return@Tool listOf(UIMessagePart.Text("Provide element_index or (x, y) coordinates."))
                    Triple(x, y, "(${x.toInt()},${y.toInt()})")
                }
                AgentCursorBus.moveTo(tx, ty, "$agentLabel clicking $targetDesc", clicking = true)
                val ok = ctrl.gesture(tx, ty, tx, ty, 80L)
                "Clicked $targetDesc at (${tx.toInt()}, ${ty.toInt()}): ok=$ok"
            }

            "type_text" -> {
                val ctrl = controller ?: return@Tool listOf(
                    UIMessagePart.Text("Accessibility PhoneUse service is not enabled.")
                )
                val text = obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val elIdx = obj["element_index"]?.jsonPrimitive?.intOrNull
                AgentCursorBus.moveTo(540f, 900f, "$agentLabel typing...", clicking = false)
                val ok = ctrl.setText(elIdx, text)
                "Typed ${text.length} chars into ${elIdx?.let { "element [$it]" } ?: "focused field"}: ok=$ok"
            }

            "scroll" -> {
                val ctrl = controller ?: return@Tool listOf(
                    UIMessagePart.Text("Accessibility PhoneUse service is not enabled.")
                )
                val dir = obj["direction"]?.jsonPrimitive?.contentOrNull?.lowercase() ?: "down"
                val x = obj["x"]?.jsonPrimitive?.floatOrNull ?: 540f
                val fromY = if (dir == "up") 700f else 1500f
                val toY = if (dir == "up") 1500f else 700f
                AgentCursorBus.moveTo(x, toY, "$agentLabel scrolling $dir", clicking = false)
                val ok = ctrl.gesture(x, fromY, x, toY, 320L)
                "Scrolled $dir: ok=$ok"
            }

            "back" -> {
                val ctrl = controller ?: return@Tool listOf(
                    UIMessagePart.Text("Accessibility PhoneUse service is not enabled.")
                )
                val ok = ctrl.pressKey(PhoneKey.BACK)
                "Pressed Back: ok=$ok"
            }

            else -> "Unsupported action: $action. Use check_status, open_url, open_extensions, inspect_page, click, type_text, scroll, or back."
        }
        listOf(UIMessagePart.Text(resultText))
    },
)
