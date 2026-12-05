package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.bridge.service.PendingPrompt
import com.example.ui.theme.MonoCodeStyle

@Composable
fun BridgePromptsOverlay(
    activePrompt: PendingPrompt?,
    onFileConfirmDecision: (Boolean) -> Unit,
    onThreeOptionSelect: (Int?) -> Unit
) {
    when (activePrompt) {
        is PendingPrompt.FileConfirmation -> {
            val isDelete = activePrompt.actionType == "DELETE"
            AlertDialog(
                onDismissRequest = { onFileConfirmDecision(false) },
                icon = {
                    Icon(
                        imageVector = if (isDelete) Icons.Filled.DeleteForever else Icons.Filled.EditNote,
                        contentDescription = null,
                        tint = if (isDelete) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary
                    )
                },
                title = {
                    Text(
                        text = if (isDelete) "Confirmar exclusão de arquivo" else "Confirmar escrita de arquivo",
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = if (isDelete) {
                                "A ponte local solicitou apagar permanentemente o arquivo abaixo:"
                            } else {
                                "A ponte local solicitou gravar conteúdo no arquivo abaixo:"
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = "${activePrompt.folderAlias}/${activePrompt.path}",
                                style = MonoCodeStyle,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                        if (activePrompt.preview.isNotBlank()) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = activePrompt.preview,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = { onFileConfirmDecision(true) },
                        colors = if (isDelete) {
                            ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            )
                        } else {
                            ButtonDefaults.buttonColors()
                        },
                        modifier = Modifier.testTag("confirm_file_action_button")
                    ) {
                        Text(if (isDelete) "Apagar" else "Confirmar escrita")
                    }
                },
                dismissButton = {
                    OutlinedButton(
                        onClick = { onFileConfirmDecision(false) },
                        modifier = Modifier.testTag("deny_file_action_button")
                    ) {
                        Text("Recusar")
                    }
                }
            )
        }

        is PendingPrompt.ThreeOptionDialog -> {
            AlertDialog(
                onDismissRequest = { onThreeOptionSelect(null) },
                icon = {
                    Icon(
                        imageVector = Icons.Filled.QuestionAnswer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                },
                title = {
                    Text(
                        text = activePrompt.title,
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (activePrompt.message.isNotBlank()) {
                            Text(
                                text = activePrompt.message,
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                        activePrompt.options.forEachIndexed { idx, label ->
                            FilledTonalButton(
                                onClick = { onThreeOptionSelect(idx) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("three_option_dialog_choice_$idx")
                            ) {
                                Text(text = label)
                            }
                        }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(
                        onClick = { onThreeOptionSelect(null) },
                        modifier = Modifier.testTag("three_option_dialog_cancel")
                    ) {
                        Text("Cancelar")
                    }
                }
            )
        }

        null -> Unit
    }
}
