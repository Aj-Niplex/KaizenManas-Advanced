package me.rerere.rikkahub.ui.pages.assistant.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.SecurityCheck
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MountAccessMode
import me.rerere.rikkahub.data.model.SecretAccessPolicy
import me.rerere.rikkahub.data.model.agentVenvSlug
import me.rerere.rikkahub.data.model.resolvedUsername
import me.rerere.rikkahub.data.secret.SecretVault
import org.koin.compose.koinInject

private val GlassSurfaceColor = Color(0xFF141416)
private val GlassBorderColor = Color.White.copy(alpha = 0.09f)
private val AllowedColor = Color(0xFF34D399)
private val AskColor = Color(0xFFFBBF24)
private val BlockedColor = Color(0xFF9CA3AF)

@Composable
fun KaizenAgentProfilePermissions(
    assistant: Assistant,
    onUpdateAssistant: (Assistant) -> Unit,
    modifier: Modifier = Modifier,
) {
    val secretVault: SecretVault = koinInject()
    val savedSecrets by secretVault.entries.collectAsStateWithLifecycle()

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Isolated .venv pill badge
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = GlassSurfaceColor,
            border = BorderStroke(1.dp, GlassBorderColor),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text(
                text = ".venv: /workspace/.venvs/${assistant.agentVenvSlug()}",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        // Card 1: TERMINAL API KEY ACCESS (Per-Agent Policy)
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = GlassSurfaceColor,
            border = BorderStroke(1.dp, GlassBorderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "TERMINAL API KEY ACCESS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )
                Text(
                    text = "AI never sees raw keys · Managed by You or ★ Lead",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                if (savedSecrets.isEmpty()) {
                    Text(
                        text = "No keys in API Key Vault yet. Add keys in Settings → API Key Vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                } else {
                    savedSecrets.forEachIndexed { index, meta ->
                        if (index > 0) {
                            HorizontalDivider(color = GlassBorderColor)
                        }
                        val policy = assistant.secretPolicies[meta.alias] ?: SecretAccessPolicy.ASK_EACH_TIME
                        val nextPolicy = when (policy) {
                            SecretAccessPolicy.ALLOWED -> SecretAccessPolicy.ASK_EACH_TIME
                            SecretAccessPolicy.ASK_EACH_TIME -> SecretAccessPolicy.BLOCKED
                            SecretAccessPolicy.BLOCKED -> SecretAccessPolicy.ALLOWED
                        }
                        val (pillLabel, pillColor) = when (policy) {
                            SecretAccessPolicy.ALLOWED -> "Allowed" to AllowedColor
                            SecretAccessPolicy.ASK_EACH_TIME -> "Ask each time" to AskColor
                            SecretAccessPolicy.BLOCKED -> "Blocked" to BlockedColor
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onUpdateAssistant(
                                        assistant.copy(
                                            secretPolicies = assistant.secretPolicies + (meta.alias to nextPolicy)
                                        )
                                    )
                                }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = HugeIcons.Key01,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = meta.alias,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = pillColor.copy(alpha = 0.16f),
                                border = BorderStroke(1.dp, pillColor.copy(alpha = 0.45f)),
                            ) {
                                Text(
                                    text = "● $pillLabel",
                                    fontSize = 12.sp,
                                    color = pillColor,
                                    fontWeight = FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card 2: WORKSPACE, OBSIDIAN MOUNTS & SANDBOX CONTROLS
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = GlassSurfaceColor,
            border = BorderStroke(1.dp, GlassBorderColor),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "WORKSPACE & MOUNTS",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.8.sp,
                )

                assistant.workspaceMounts.forEachIndexed { index, mount ->
                    if (index > 0) {
                        HorizontalDivider(color = GlassBorderColor)
                    }
                    val nextMode = when (mount.mode) {
                        MountAccessMode.RO -> MountAccessMode.ASK
                        MountAccessMode.ASK -> MountAccessMode.RW
                        MountAccessMode.RW -> MountAccessMode.RO
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                val updated = assistant.workspaceMounts.mapIndexed { i, m ->
                                    if (i == index) m.copy(mode = nextMode) else m
                                }
                                onUpdateAssistant(assistant.copy(workspaceMounts = updated))
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(
                            imageVector = HugeIcons.Folder01,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mount.mountPath,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Text(
                                text = mount.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = Color.White.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, GlassBorderColor),
                        ) {
                            Text(
                                text = mount.mode.name,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = GlassBorderColor)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.SecurityCheck,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Shell Guard Approvals",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = assistant.shellGuardEnabled,
                        onCheckedChange = { onUpdateAssistant(assistant.copy(shellGuardEnabled = it)) },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "★ Lead Agent (Can manage subagents)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = assistant.isLead,
                        onCheckedChange = { onUpdateAssistant(assistant.copy(isLead = it)) },
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Pin to Top Showcase",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Switch(
                        checked = assistant.isPinned,
                        onCheckedChange = { onUpdateAssistant(assistant.copy(isPinned = it)) },
                    )
                }

                Spacer(modifier = Modifier.size(2.dp))
            }
        }
    }
}
