package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GppGood
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.bridge.service.BridgeRuntimeState
import com.example.ui.BridgeTab
import com.example.ui.theme.MonoCodeStyle

@Composable
fun BridgeDashboardScreen(
    runtimeState: BridgeRuntimeState,
    accessibilityConnected: Boolean,
    folderCount: Int,
    activeModuleCount: Int,
    historyCount: Int,
    blockedCount: Int,
    onToggleBridge: (Boolean) -> Unit,
    onStopAll: () -> Unit,
    onCopyToken: () -> Unit,
    onRotateToken: () -> Unit,
    onToggleTokenVisibility: (Boolean) -> Unit,
    onCopyAgentsMd: () -> Unit,
    onNavigateTab: (BridgeTab) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            BridgeHeroStatusCard(
                runtimeState = runtimeState,
                onToggleBridge = onToggleBridge,
                onStopAll = onStopAll
            )
        }

        item {
            SessionTokenCard(
                runtimeState = runtimeState,
                onCopyToken = onCopyToken,
                onRotateToken = onRotateToken,
                onToggleReveal = onToggleTokenVisibility
            )
        }

        item {
            Text(
                text = "Telemetria e módulos",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TelemetryTile(
                        title = "Acessibilidade",
                        value = if (accessibilityConnected) "Conectada" else "Inativa",
                        subtitle = "Tela, gestos e PNG",
                        icon = Icons.Filled.AccessibilityNew,
                        accent = if (accessibilityConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary,
                        testTag = "tile_accessibility",
                        onClick = { onNavigateTab(BridgeTab.PERMISSIONS) },
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        title = "Pastas SAF",
                        value = "$folderCount",
                        subtitle = "Escrita pede aceite",
                        icon = Icons.Filled.FolderOpen,
                        accent = MaterialTheme.colorScheme.secondary,
                        testTag = "tile_saf_folders",
                        onClick = { onNavigateTab(BridgeTab.PERMISSIONS) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TelemetryTile(
                        title = "Módulos ativos",
                        value = "$activeModuleCount / 5",
                        subtitle = "Sensores, GPS, lanterna",
                        icon = Icons.Filled.Sensors,
                        accent = MaterialTheme.colorScheme.secondary,
                        testTag = "tile_modules",
                        onClick = { onNavigateTab(BridgeTab.PERMISSIONS) },
                        modifier = Modifier.weight(1f)
                    )
                    TelemetryTile(
                        title = "Histórico",
                        value = "$historyCount",
                        subtitle = if (blockedCount > 0) "$blockedCount bloqueios" else "Auditoria local",
                        icon = Icons.Filled.History,
                        accent = if (blockedCount > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        testTag = "tile_history",
                        onClick = { onNavigateTab(BridgeTab.HISTORY) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        item {
            OpenCodeQuickCard(
                onCopyAgentsMd = onCopyAgentsMd,
                onOpenAgentsTab = { onNavigateTab(BridgeTab.AGENTS) }
            )
        }

        item {
            SecurityGuaranteesCard()
        }
    }
}

@Composable
private fun BridgeHeroStatusCard(
    runtimeState: BridgeRuntimeState,
    onToggleBridge: (Boolean) -> Unit,
    onStopAll: () -> Unit
) {
    val isOnline = runtimeState.isRunning
    val primaryColor = MaterialTheme.colorScheme.primary
    val outlineColor = MaterialTheme.colorScheme.outline
    val statusAccent by animateColorAsState(
        targetValue = if (isOnline) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
        label = "status_accent"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "radar_pulse")
    val pulseProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_progress"
    )

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (isOnline) primaryColor.copy(alpha = 0.55f) else outlineColor.copy(alpha = 0.5f)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = if (isOnline) {
                            listOf(
                                primaryColor.copy(alpha = 0.14f),
                                MaterialTheme.colorScheme.secondary.copy(alpha = 0.06f),
                                Color.Transparent
                            )
                        } else {
                            listOf(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                Color.Transparent
                            )
                        }
                    )
                )
        ) {
            // Decorative telemetry radar canvas in top-right corner
            Canvas(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(130.dp)
            ) {
                val center = Offset(size.width * 0.72f, size.height * 0.28f)
                if (isOnline) {
                    val r1 = size.minDimension * 0.18f + (size.minDimension * 0.45f * pulseProgress)
                    drawCircle(
                        color = primaryColor.copy(alpha = (1f - pulseProgress) * 0.35f),
                        radius = r1,
                        center = center,
                        style = Stroke(width = 2.dp.toPx())
                    )
                    drawCircle(
                        color = primaryColor.copy(alpha = 0.18f),
                        radius = size.minDimension * 0.24f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                } else {
                    drawCircle(
                        color = outlineColor.copy(alpha = 0.22f),
                        radius = size.minDimension * 0.28f,
                        center = center,
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(statusAccent)
                            )
                            Text(
                                text = if (isOnline) {
                                    stringResource(R.string.bridge_status_online)
                                } else {
                                    stringResource(R.string.bridge_status_offline)
                                },
                                style = MaterialTheme.typography.labelLarge,
                                color = statusAccent
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Ponte do Aparelho",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Switch(
                        checked = isOnline,
                        onCheckedChange = onToggleBridge,
                        modifier = Modifier
                            .testTag("bridge_power_switch")
                            .semantics {
                                contentDescription = if (isOnline) "Desligar ponte local" else "Ligar ponte local"
                            },
                        thumbContent = {
                            Icon(
                                imageVector = Icons.Filled.PowerSettingsNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                            checkedTrackColor = primaryColor
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "http://${stringResource(R.string.bridge_bind_address)}",
                            style = MonoCodeStyle,
                            color = if (isOnline) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "SOMENTE LOOPBACK",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                        )
                    }
                }

                Text(
                    text = if (isOnline) {
                        "Aceitando chamadas locais autenticadas por token. Ações registradas nesta sessão: ${runtimeState.sessionActionCount}."
                    } else {
                        "Desligada por padrão. Ligue somente quando quiser conectar o OpenCode ou scripts curl locais."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                AnimatedVisibility(visible = isOnline) {
                    Button(
                        onClick = onStopAll,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("emergency_stop_all_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            imageVector = Icons.Filled.StopCircle,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = stringResource(R.string.bridge_stop_all),
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SessionTokenCard(
    runtimeState: BridgeRuntimeState,
    onCopyToken: () -> Unit,
    onRotateToken: () -> Unit,
    onToggleReveal: (Boolean) -> Unit
) {
    val token = runtimeState.sessionToken
    val revealed = runtimeState.isTokenRevealed

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Key,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = stringResource(R.string.token_section_title),
                        style = MaterialTheme.typography.titleMedium
                    )
                }

                if (token != null) {
                    IconButton(
                        onClick = { onToggleReveal(!revealed) },
                        modifier = Modifier.testTag("token_visibility_button")
                    ) {
                        Icon(
                            imageVector = if (revealed) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = if (revealed) {
                                stringResource(R.string.token_hide)
                            } else {
                                stringResource(R.string.token_reveal)
                            }
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(
                    text = when {
                        token == null -> stringResource(R.string.token_offline_placeholder)
                        revealed -> token
                        else -> "${token.take(6)}••••••••••••••••••••••••••••••••••••••${token.takeLast(4)}"
                    },
                    style = MonoCodeStyle,
                    color = if (token != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(12.dp)
                        .semantics { contentDescription = "bridge_token_value" }
                )
            }

            Text(
                text = stringResource(R.string.token_required_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (token != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onCopyToken,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("token_copy_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ContentCopy,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.token_copy))
                    }

                    OutlinedButton(
                        onClick = onRotateToken,
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("token_rotate_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.token_rotate))
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .testTag(testTag)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = accent,
                    modifier = Modifier.size(20.dp)
                )
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpenCodeQuickCard(
    onCopyAgentsMd: () -> Unit,
    onOpenAgentsTab: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Terminal,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "Instruções AGENTS.md para OpenCode",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = "Copie o guia completo com exemplos curl, GET /app/help e regras de confirmação para colar no projeto do OpenCode.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onCopyAgentsMd,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("dashboard_copy_agents_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.ContentCopy,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.agents_copy_button))
                }
                OutlinedButton(
                    onClick = onOpenAgentsTab,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("dashboard_view_agents_button")
                ) {
                    Text(text = "Abrir")
                }
            }
        }
    }
}

@Composable
private fun SecurityGuaranteesCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.GppGood,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Proteções sempre ativas",
                    style = MaterialTheme.typography.titleMedium
                )
            }
            Text(
                text = "• Recusa ler campos de senha, o token da ponte e pastas de credenciais (.ssh, .aws, .env, senhas, keystores).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "• Escrever ou apagar arquivos via SAF exige confirmação interativa antes de executar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "• Notificação fixa exibe o botão Parar tudo para corte imediato.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
