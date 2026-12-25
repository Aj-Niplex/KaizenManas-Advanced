package me.rerere.rikkahub.data.ai.tools.local

import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import me.rerere.ai.core.InputSchema
import me.rerere.ai.core.Tool
import me.rerere.ai.ui.UIMessagePart
import me.rerere.rikkahub.data.secret.SecretVault
import me.rerere.rikkahub.data.secret.formatSecretPlaceholder
import me.rerere.rikkahub.data.secret.normalizeEnvVarName
import me.rerere.rikkahub.data.secret.normalizeSecretAlias
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.rerere.rikkahub.data.model.Assistant
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

const val REQUEST_SECRET_TOOL_NAME = "request_secret"
const val LIST_SECRETS_TOOL_NAME = "list_secrets"
const val SAVE_SECRET_TOOL_NAME = "save_secret"
const val DELETE_SECRET_TOOL_NAME = "delete_secret"
const val VAULT_HTTP_REQUEST_TOOL_NAME = "vault_http_request"

internal fun buildRequestSecretTool(): Tool = Tool(
    name = REQUEST_SECRET_TOOL_NAME,
    description = """
        Ask the user to securely enter or update an API key or auth token in the device's encrypted API Key Vault.
        Prefer this tool when you do not yet have the key value, so the user can enter it in a private masked card.
        Call with a short uppercase alias (for example GITHUB_TOKEN or OPENAI_API_KEY).
        Saved keys are automatically available as environment variables (${'$'}ALIAS) and {{secret:ALIAS}} placeholders in workspace_shell.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("alias", buildJsonObject {
                    put("type", "string")
                    put(
                        "description",
                        "Short uppercase identifier for this key, e.g. GITHUB_TOKEN or SERVICE_API_KEY"
                    )
                })
                put("label", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional human-friendly display name shown to the user")
                })
                put("reason", buildJsonObject {
                    put("type", "string")
                    put("description", "Brief explanation of why this API key is needed or being updated")
                })
            },
            required = listOf("alias"),
        )
    },
    needsApproval = { true },
    execute = {
        error("request_secret tool should be handled by HITL flow")
    },
)

internal fun buildListSecretsTool(secretVault: SecretVault): Tool = Tool(
    name = LIST_SECRETS_TOOL_NAME,
    description = """
        Check which API keys and tokens are currently saved in the device's encrypted API Key Vault.
        Returns only key names, environment variable names (${'$'}ALIAS), placeholders ({{secret:ALIAS}}), and timestamps—never actual secret values.
        Call this first to check if a key is already available before requesting or saving one.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {},
            required = emptyList(),
        )
    },
    needsApproval = { false },
    execute = {
        val payload = buildJsonObject {
            put("secrets", buildJsonArray {
                secretVault.listMetadata().forEach { item ->
                    add(
                        buildJsonObject {
                            put("alias", item.alias)
                            put("label", item.label)
                            put("available", true)
                            put("envVar", "\$${item.envVarName}")
                            put("placeholder", item.placeholder)
                            put("updatedAtMillis", item.updatedAtMillis)
                        }
                    )
                }
            })
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

internal fun buildSaveSecretTool(secretVault: SecretVault): Tool = Tool(
    name = SAVE_SECRET_TOOL_NAME,
    description = """
        Save or update an API key, OAuth refresh token, or secret directly in the device's encrypted API Key Vault
        when the user explicitly provided the secret or asked you to store it.
        The secret is stored encrypted on-device and automatically injected as ${'$'}ALIAS into workspace_shell commands.
        Never echo the raw secret value back in your reply.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("alias", buildJsonObject {
                    put("type", "string")
                    put("description", "Short uppercase identifier for this key, e.g. GOOGLE_REFRESH_TOKEN or OPENAI_API_KEY")
                })
                put("value", buildJsonObject {
                    put("type", "string")
                    put("description", "The secret value to store encrypted in the device Vault")
                })
                put("label", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional human-friendly display name for this secret")
                })
            },
            required = listOf("alias", "value"),
        )
    },
    needsApproval = { true },
    execute = { args ->
        val rawAlias = args.jsonObject["alias"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val value = args.jsonObject["value"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val label = args.jsonObject["label"]?.jsonPrimitive?.contentOrNull?.trim()
        val alias = normalizeSecretAlias(rawAlias)
        if (alias.isBlank()) error("Invalid secret alias")
        if (value.isBlank()) error("Secret value must not be blank")

        val meta = secretVault.saveSecret(alias = alias, secretValue = value, label = label.orEmpty())
        val payload = buildJsonObject {
            put("saved", true)
            put("alias", meta.alias)
            put("label", meta.label)
            put("envVar", "\$${normalizeEnvVarName(meta.alias)}")
            put("placeholder", formatSecretPlaceholder(meta.alias))
            put("updatedAtMillis", meta.updatedAtMillis)
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

internal fun buildDeleteSecretTool(secretVault: SecretVault): Tool = Tool(
    name = DELETE_SECRET_TOOL_NAME,
    description = "Delete a stored API key or secret from the device's encrypted API Key Vault by its alias.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("alias", buildJsonObject {
                    put("type", "string")
                    put("description", "The alias of the secret to delete, e.g. GOOGLE_REFRESH_TOKEN")
                })
            },
            required = listOf("alias"),
        )
    },
    needsApproval = { true },
    execute = { args ->
        val rawAlias = args.jsonObject["alias"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val alias = normalizeSecretAlias(rawAlias)
        if (alias.isBlank()) error("Invalid secret alias")
        val deleted = secretVault.deleteSecret(alias)
        val payload = buildJsonObject {
            put("deleted", deleted)
            put("alias", alias)
        }
        listOf(UIMessagePart.Text(payload.toString()))
    },
)

private val VAULT_HTTP_PLACEHOLDER_REGEX = Regex("""\{\{\s*secret\s*:\s*([A-Za-z0-9_.-]+)\s*\}\}""")

internal fun buildVaultHttpRequestTool(
    secretVault: SecretVault,
    okHttpClient: OkHttpClient,
    assistant: Assistant,
): Tool = Tool(
    name = VAULT_HTTP_REQUEST_TOOL_NAME,
    description = """
        Perform an outbound HTTP/HTTPS API request directly on the Android host outside PRoot,
        injecting encrypted Vault credentials via {{secret:ALIAS}} placeholders in the URL, headers, or body.
        Raw API keys never enter shell arguments, environment variables, or model context, and responses are automatically redacted.
    """.trimIndent().replace("\n", " "),
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("method", buildJsonObject {
                    put("type", "string")
                    put("description", "HTTP method: GET, POST, PUT, PATCH, DELETE, or HEAD (default GET)")
                })
                put("url", buildJsonObject {
                    put("type", "string")
                    put("description", "Target https:// or http:// URL (may contain {{secret:ALIAS}})")
                })
                put("headers", buildJsonObject {
                    put("type", "object")
                    put("description", "Optional JSON object of HTTP headers (values may contain {{secret:ALIAS}} e.g. 'Bearer {{secret:GITHUB_TOKEN}}')")
                })
                put("body", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional request body string (may contain {{secret:ALIAS}})")
                })
                put("content_type", buildJsonObject {
                    put("type", "string")
                    put("description", "Optional Content-Type header for body (default application/json; charset=utf-8)")
                })
            },
            required = listOf("url"),
        )
    },
    needsApproval = { args ->
        val rawPayload = args.toString()
        secretVault.requiresApprovalForCommand(rawPayload, assistant.secretPolicies)
    },
    execute = { args ->
        val obj = args.jsonObject
        val method = (obj["method"]?.jsonPrimitive?.contentOrNull?.trim()?.uppercase()).orEmpty().ifBlank { "GET" }
        val allowedMethods = setOf("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD")
        require(method in allowedMethods) { "Unsupported HTTP method: $method" }

        val rawUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        require(rawUrl.startsWith("https://", ignoreCase = true) || rawUrl.startsWith("http://", ignoreCase = true)) {
            "URL must start with https:// or http://"
        }

        fun resolveText(input: String): String = VAULT_HTTP_PLACEHOLDER_REGEX.replace(input) { match ->
            val alias = match.groupValues[1]
            secretVault.resolveSecretForPolicy(alias, assistant.secretPolicies)
        }

        val resolvedUrl = resolveText(rawUrl)
        val reqBuilder = Request.Builder().url(resolvedUrl)

        val headersObj = obj["headers"]?.jsonObject
        headersObj?.forEach { (k, v) ->
            val rawVal = v.jsonPrimitive.contentOrNull ?: return@forEach
            reqBuilder.header(k, resolveText(rawVal))
        }

        val rawBody = obj["body"]?.jsonPrimitive?.contentOrNull
        val contentType = obj["content_type"]?.jsonPrimitive?.contentOrNull?.trim()
            ?.takeIf { it.isNotBlank() } ?: "application/json; charset=utf-8"

        when (method) {
            "GET", "HEAD" -> reqBuilder.method(method, null)
            "DELETE" -> {
                val body = rawBody?.let { resolveText(it).toRequestBody(contentType.toMediaTypeOrNull()) }
                reqBuilder.method(method, body)
            }
            else -> {
                val body = resolveText(rawBody.orEmpty()).toRequestBody(contentType.toMediaTypeOrNull())
                reqBuilder.method(method, body)
            }
        }

        val resultText = withContext(Dispatchers.IO) {
            okHttpClient.newCall(reqBuilder.build()).execute().use { resp ->
                val rawRespBody = resp.body?.string().orEmpty()
                val clipped = if (rawRespBody.length > 16_000) {
                    rawRespBody.take(16_000) + "\n... [truncated ${rawRespBody.length - 16_000} chars]"
                } else {
                    rawRespBody
                }
                val payload = buildJsonObject {
                    put("status", resp.code)
                    put("ok", resp.isSuccessful)
                    put("body", secretVault.redactSecrets(clipped))
                }
                payload.toString()
            }
        }
        listOf(UIMessagePart.Text(secretVault.redactSecrets(resultText)))
    },
)
