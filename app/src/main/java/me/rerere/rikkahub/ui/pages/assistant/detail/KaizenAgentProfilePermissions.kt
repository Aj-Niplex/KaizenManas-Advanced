package me.rerere.rikkahub.ui.pages.assistant.detail

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import me.rerere.hugeicons.HugeIcons
import me.rerere.hugeicons.stroke.Folder01
import me.rerere.hugeicons.stroke.Key01
import me.rerere.hugeicons.stroke.Pin
import me.rerere.hugeicons.stroke.SecurityCheck
import me.rerere.hugeicons.stroke.Star
import me.rerere.rikkahub.data.model.Assistant
import me.rerere.rikkahub.data.model.MountAccessMode
import me.rerere.rikkahub.data.model.SecretAccessPolicy
import me.rerere.rikkahub.data.model.agentVenvSlug
import me.rerere.rikkahub.data.secret.SecretVault
import me.rerere.rikkahub.ui.components.ui.KawaiiSwitch
import me.rerere.rikkahub.ui.theme.KawaiiAmoledTokens
import org.koin.compose.koinInject

private val GlassBorderBrush = Brush.verticalGradient(
    colors = listOf(
        KawaiiAmoledTokens.GlassBorderTop,
        KawaiiAmoledTokens.GlassBorderBottom,
    )
)

@Composable
private fun KawaiiSectionTitle(text: String, dotColor: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = KawaiiAmoledTokens.TextSecondary,
        )
    }
}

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
        // Isolated .venv SkyCloud pastel pill badge
        Surface(
            shape = CircleShape,
            color = KawaiiAmoledTokens.SkyCloud.copy(alpha = 0.14f),
            border = BorderStroke(1.dp, KawaiiAmoledTokens.SkyCloud.copy(alpha = 0.36f)),
            modifier = Modifier.align(Alignment.CenterHorizontally),
        ) {
            Text(
                text = ".venv: /workspace/.venvs/${assistant.agentVenvSlug()}",
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                color = KawaiiAmoledTokens.SkyCloud,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }

        // Card 1: Terminal API Key Access (Per-Agent Policy)
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = KawaiiAmoledTokens.GlassSurface,
            border = BorderStroke(1.dp, GlassBorderBrush),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KawaiiSectionTitle("Terminal API Key Access", KawaiiAmoledTokens.PeachButter)
                Text(
                    text = "AI never sees raw keys · Managed by You or ★ Lead",
                    style = MaterialTheme.typography.bodySmall,
                    color = KawaiiAmoledTokens.TextMuted,
                )

                if (savedSecrets.isEmpty()) {
                    Text(
                        text = "No keys in API Key Vault yet. Add keys in Settings → API Key Vault.",
                        style = MaterialTheme.typography.bodySmall,
                        color = KawaiiAmoledTokens.TextSecondary.copy(alpha = 0.85f),
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                } else {
                    savedSecrets.forEachIndexed { index, meta ->
                        if (index > 0) {
                            HorizontalDivider(color = KawaiiAmoledTokens.GlassDivider)
                        }
                        val policy = assistant.secretPolicies[meta.alias] ?: SecretAccessPolicy.ASK_EACH_TIME
                        val nextPolicy = when (policy) {
                            SecretAccessPolicy.ALLOWED -> SecretAccessPolicy.ASK_EACH_TIME
                            SecretAccessPolicy.ASK_EACH_TIME -> SecretAccessPolicy.BLOCKED
                            SecretAccessPolicy.BLOCKED -> SecretAccessPolicy.ALLOWED
                        }
                        val (pillLabel, pillColor) = when (policy) {
                            SecretAccessPolicy.ALLOWED -> "Allowed" to KawaiiAmoledTokens.MintMacaron
                            SecretAccessPolicy.ASK_EACH_TIME -> "Ask each time" to KawaiiAmoledTokens.PeachButter
                            SecretAccessPolicy.BLOCKED -> "Blocked" to KawaiiAmoledTokens.BerryRose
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
                                tint = KawaiiAmoledTokens.PeachButter,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = meta.alias,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodyMedium,
                                color = KawaiiAmoledTokens.TextPrimary,
                                modifier = Modifier.weight(1f),
                            )
                            Surface(
                                shape = CircleShape,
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

        // Card 2: Workspace, Obsidian Mounts & Sandbox Controls
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = KawaiiAmoledTokens.GlassSurface,
            border = BorderStroke(1.dp, GlassBorderBrush),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                KawaiiSectionTitle("Workspace & Mounts", KawaiiAmoledTokens.LavenderMist)

                assistant.workspaceMounts.forEachIndexed { index, mount ->
                    if (index > 0) {
                        HorizontalDivider(color = KawaiiAmoledTokens.GlassDivider)
                    }
                    val nextMode = when (mount.mode) {
                        MountAccessMode.RO -> MountAccessMode.ASK
                        MountAccessMode.ASK -> MountAccessMode.RW
                        MountAccessMode.RW -> MountAccessMode.RO
                    }
                    val modeColor = when (mount.mode) {
                        MountAccessMode.RO -> KawaiiAmoledTokens.SkyCloud
                        MountAccessMode.ASK -> KawaiiAmoledTokens.PeachButter
                        MountAccessMode.RW -> KawaiiAmoledTokens.MintMacaron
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
                            tint = modeColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = mount.mountPath,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodyMedium,
                                color = KawaiiAmoledTokens.TextPrimary,
                            )
                            Text(
                                text = mount.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = KawaiiAmoledTokens.TextSecondary,
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = modeColor.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, modeColor.copy(alpha = 0.45f)),
                        ) {
                            Text(
                                text = mount.mode.name,
                                fontSize = 12.sp,
                                color = modeColor,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }
                }

                HorizontalDivider(color = KawaiiAmoledTokens.GlassDivider)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateAssistant(assistant.copy(shellGuardEnabled = !assistant.shellGuardEnabled)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.SecurityCheck,
                        contentDescription = null,
                        tint = KawaiiAmoledTokens.MintMacaron,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Shell Guard Approvals",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KawaiiAmoledTokens.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    KawaiiSwitch(
                        checked = assistant.shellGuardEnabled,
                        onCheckedChange = { onUpdateAssistant(assistant.copy(shellGuardEnabled = it)) },
                        accentColor = KawaiiAmoledTokens.MintMacaron,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateAssistant(assistant.copy(isLead = !assistant.isLead)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Star,
                        contentDescription = null,
                        tint = KawaiiAmoledTokens.ButterCream,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Lead Agent (Can manage subagents)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KawaiiAmoledTokens.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    KawaiiSwitch(
                        checked = assistant.isLead,
                        onCheckedChange = { onUpdateAssistant(assistant.copy(isLead = it)) },
                        accentColor = KawaiiAmoledTokens.ButterCream,
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdateAssistant(assistant.copy(isPinned = !assistant.isPinned)) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = HugeIcons.Pin,
                        contentDescription = null,
                        tint = KawaiiAmoledTokens.SakuraPink,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = "Pin to Top Showcase",
                        style = MaterialTheme.typography.bodyMedium,
                        color = KawaiiAmoledTokens.TextPrimary,
                        modifier = Modifier.weight(1f),
                    )
                    KawaiiSwitch(
                        checked = assistant.isPinned,
                        onCheckedChange = { onUpdateAssistant(assistant.copy(isPinned = it)) },
                        accentColor = KawaiiAmoledTokens.SakuraPink,
                    )
                }

                Spacer(modifier = Modifier.size(2.dp))
            }
        }
    }
}
