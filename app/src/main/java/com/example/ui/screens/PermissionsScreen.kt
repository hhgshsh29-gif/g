package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessibilityNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Sensors
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AuthorizedFolderEntity
import com.example.data.HardwarePermissionsState
import com.example.ui.OsPermissionsSnapshot
import com.example.ui.theme.MonoCodeStyle

@Composable
fun PermissionsScreen(
    accessibilityConnected: Boolean,
    folders: List<AuthorizedFolderEntity>,
    hardwarePermissions: HardwarePermissionsState,
    osPermissions: OsPermissionsSnapshot,
    isTorchOn: Boolean,
    onOpenAccessibilitySettings: () -> Unit,
    onAddSafFolder: () -> Unit,
    onRevokeSafFolder: (AuthorizedFolderEntity) -> Unit,
    onToggleSensors: (Boolean) -> Unit,
    onToggleLocation: (Boolean) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onToggleTorch: (Boolean) -> Unit,
    onRequestCameraPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Permissões e módulos",
                style = MaterialTheme.typography.headlineSmall
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Cada recurso tem sua própria permissão e começa desligado por padrão.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // 1. AccessibilityService card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.AccessibilityNew,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Acessibilidade (/screen/*)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        StatusBadge(
                            text = if (accessibilityConnected) "ATIVO" else "INATIVO",
                            active = accessibilityConnected
                        )
                    }
                    Text(
                        text = "Lê árvore da tela com coordenadas (ocultando senhas e token), toca por texto ou x/y, digita, desliza, aciona Voltar/Início e captura PNG.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FilledTonalButton(
                        onClick = onOpenAccessibilitySettings,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_accessibility_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.OpenInNew,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (accessibilityConnected) {
                                "Gerenciar em Acessibilidade"
                            } else {
                                "Ativar serviço de Acessibilidade"
                            }
                        )
                    }
                }
            }
        }

        // 2. Storage Access Framework folder-by-folder card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary
                            )
                            Text(
                                text = "Pastas SAF (/files/*)",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        StatusBadge(text = "${folders.size} pasta(s)", active = folders.isNotEmpty())
                    }

                    Text(
                        text = "Autorize pasta por pasta via Storage Access Framework. Escrever e apagar sempre pedem confirmação. Pastas de credenciais são bloqueadas automaticamente.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (folders.isEmpty()) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.saf_empty_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            folders.forEachIndexed { idx, folder ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.alias,
                                            style = MonoCodeStyle,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Text(
                                            text = folder.displayName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { onRevokeSafFolder(folder) },
                                        modifier = Modifier.testTag("revoke_folder_${folder.alias}")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Revogar acesso da pasta ${folder.alias}",
                                            tint = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Button(
                        onClick = onAddSafFolder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("saf_add_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(text = stringResource(R.string.saf_add_folder))
                    }
                }
            }
        }

        // 3. Hardware per-module permission cards
        item {
            Text(
                text = "Hardware — permissão própria",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 4.dp)
            )
        }

        item {
            HardwarePermissionCard(
                icon = Icons.Filled.Sensors,
                title = "Sensores",
                endpoint = "GET /hardware/sensors",
                description = "Permite ler snapshot instantâneo de acelerômetro, giroscópio, luminosidade, magnetômetro, pressão e proximidade.",
                moduleEnabled = hardwarePermissions.allowSensors,
                osPermissionNeeded = false,
                osPermissionGranted = true,
                extraStatus = null,
                switchTestTag = "perm_sensors_switch",
                grantTestTag = null,
                onToggleModule = onToggleSensors,
                onRequestOsPermission = {}
            )
        }

        item {
            HardwarePermissionCard(
                icon = Icons.Filled.LocationOn,
                title = "Localização",
                endpoint = "GET /hardware/location",
                description = "Permite consultar coordenadas atuais ou última posição conhecida. Requer chave própria e permissão de localização do Android.",
                moduleEnabled = hardwarePermissions.allowLocation,
                osPermissionNeeded = true,
                osPermissionGranted = osPermissions.locationGranted,
                extraStatus = if (osPermissions.locationGranted) "Permissão Android concedida" else "Requer permissão de Localização",
                switchTestTag = "perm_location_switch",
                grantTestTag = "grant_location_permission_button",
                onToggleModule = onToggleLocation,
                onRequestOsPermission = onRequestLocationPermission
            )
        }

        item {
            HardwarePermissionCard(
                icon = Icons.Filled.FlashlightOn,
                title = "Lanterna",
                endpoint = "POST /hardware/torch",
                description = "Permite ligar ou desligar o flash traseiro. Requer chave própria e permissão de Câmera do Android.",
                moduleEnabled = hardwarePermissions.allowTorch,
                osPermissionNeeded = true,
                osPermissionGranted = osPermissions.cameraGranted,
                extraStatus = buildString {
                    append(if (osPermissions.cameraGranted) "Permissão Câmera concedida" else "Requer permissão de Câmera")
                    if (isTorchOn) append(" • Lanterna ACESA")
                },
                switchTestTag = "perm_torch_switch",
                grantTestTag = "grant_camera_permission_button",
                onToggleModule = onToggleTorch,
                onRequestOsPermission = onRequestCameraPermission
            )
        }

        // 4. Notifications runtime permission card
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.medium,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                            Text(
                                text = "Notificações e Parar tudo",
                                style = MaterialTheme.typography.titleMedium
                            )
                        }
                        StatusBadge(
                            text = if (osPermissions.notificationsGranted) "CONCEDIDA" else "PENDENTE",
                            active = osPermissions.notificationsGranted
                        )
                    }
                    Text(
                        text = "Necessária para exibir a notificação persistente com o botão Parar tudo, alertas de /device/notify e confirmações em segundo plano.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!osPermissions.notificationsGranted) {
                        FilledTonalButton(
                            onClick = onRequestNotificationPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_notifications_permission_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Shield,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = "Conceder permissão de notificações")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwarePermissionCard(
    icon: ImageVector,
    title: String,
    endpoint: String,
    description: String,
    moduleEnabled: Boolean,
    osPermissionNeeded: Boolean,
    osPermissionGranted: Boolean,
    extraStatus: String?,
    switchTestTag: String,
    grantTestTag: String?,
    onToggleModule: (Boolean) -> Unit,
    onRequestOsPermission: () -> Unit
) {
    val fullyReady = moduleEnabled && (!osPermissionNeeded || osPermissionGranted)
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            width = 1.dp,
            color = if (fullyReady) MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (fullyReady) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column {
                        Text(text = title, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = endpoint,
                            style = MonoCodeStyle,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
                Switch(
                    checked = moduleEnabled,
                    onCheckedChange = onToggleModule,
                    modifier = Modifier
                        .testTag(switchTestTag)
                        .semantics { contentDescription = "Autorizar módulo $title" }
                )
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (extraStatus != null) {
                StatusBadge(
                    text = extraStatus,
                    active = osPermissionGranted
                )
            }

            if (osPermissionNeeded && !osPermissionGranted && grantTestTag != null) {
                FilledTonalButton(
                    onClick = onRequestOsPermission,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag(grantTestTag)
                ) {
                    Text(text = "Conceder permissão do Android para $title")
                }
            }
        }
    }
}

@Composable
private fun StatusBadge(
    text: String,
    active: Boolean,
    accentOverride: Color? = null
) {
    val bg = when {
        accentOverride != null -> accentOverride.copy(alpha = 0.16f)
        active -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val fg = when {
        accentOverride != null -> accentOverride
        active -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
