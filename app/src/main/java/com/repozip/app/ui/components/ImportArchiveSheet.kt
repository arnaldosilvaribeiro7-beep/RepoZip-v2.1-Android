package com.repozip.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.repozip.app.data.ClipboardHelper
import com.repozip.app.model.ExtractedArchiveSummary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatPickerBottomSheet(
    onDismiss: () -> Unit,
    onPickFormat: (String) -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            Text(
                text = "Importar projeto compactado",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)
            )
            ListItem(
                headlineContent = { Text("Importar arquivo .ZIP") },
                supportingContent = { Text("Recomendado — descompacta pastas e arquivos automaticamente") },
                leadingContent = {
                    Icon(Icons.Default.FolderZip, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                },
                modifier = Modifier.clickable { onPickFormat("ZIP") }
            )
            ListItem(
                headlineContent = { Text("Importar arquivo .TAR.GZ / .TGZ") },
                supportingContent = { Text("Pacote tar compactado com gzip") },
                leadingContent = { Icon(Icons.Default.Archive, contentDescription = null) },
                modifier = Modifier.clickable { onPickFormat("TAR.GZ") }
            )
            ListItem(
                headlineContent = { Text("Importar arquivo .GZ") },
                supportingContent = { Text("Arquivo único compactado com gzip") },
                leadingContent = { Icon(Icons.Default.Archive, contentDescription = null) },
                modifier = Modifier.clickable { onPickFormat("GZ") }
            )
        }
    }
}

@Composable
fun RawCopyChoiceDialog(
    fileName: String,
    rawUrl: String,
    rawContent: String?,
    onDismiss: () -> Unit,
    onCopied: (String) -> Unit
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copiar Raw ($fileName)") },
        text = {
            Column {
                Text(
                    text = "Escolha como deseja copiar:",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                ListItem(
                    headlineContent = { Text("Apenas URL Raw") },
                    supportingContent = { Text("Copia o link direto raw.githubusercontent.com") },
                    leadingContent = { Icon(Icons.Default.Link, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable {
                        ClipboardHelper.copyText(context, "Raw URL", rawUrl)
                        onCopied("URL Raw copiada!")
                    }
                )
                ListItem(
                    headlineContent = { Text("Modo Executor (loadstring)") },
                    supportingContent = { Text("loadstring(game:HttpGet(\"...\"))()") },
                    leadingContent = { Icon(Icons.Default.Code, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                    modifier = Modifier.clickable {
                        val script = ClipboardHelper.buildLoadstring(rawUrl)
                        ClipboardHelper.copyText(context, "Loadstring", script)
                        onCopied("Loadstring copiado para o executor!")
                    }
                )
                if (rawContent != null) {
                    ListItem(
                        headlineContent = { Text("Conteúdo do arquivo") },
                        supportingContent = { Text("Copia o código/texto bruto completo") },
                        leadingContent = { Icon(Icons.Default.ContentCopy, contentDescription = null) },
                        modifier = Modifier.clickable {
                            ClipboardHelper.copyText(context, fileName, rawContent)
                            onCopied("Conteúdo bruto copiado!")
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Fechar")
            }
        }
    )
}

@Composable
fun CreateRepoFromArchiveDialog(
    summary: ExtractedArchiveSummary,
    isUploading: Boolean,
    progressText: String?,
    progressFraction: Float,
    onDismiss: () -> Unit,
    onConfirmUpload: (repoName: String, description: String, isPrivate: Boolean) -> Unit
) {
    val defaultName = remember(summary.archiveName) {
        summary.archiveName
            .substringBeforeLast(".tar.gz")
            .substringBeforeLast(".")
            .replace(Regex("[^A-Za-z0-9._-]"), "-")
            .trim('-')
    }
    var repoName by remember { mutableStateOf(defaultName) }
    var repoDescription by remember { mutableStateOf("") }
    var isPrivate by remember { mutableStateOf(false) }

    val isNameValid = repoName.isNotBlank() && !repoName.contains(' ')
    val isDescValid = repoDescription.isNotBlank()

    AlertDialog(
        onDismissRequest = { if (!isUploading) onDismiss() },
        title = { Text("Enviar para novo repositório") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "${summary.entries.size} arquivos extraídos (${summary.totalSizeBytes / 1024} KB). O arquivo ${summary.archiveFormat} original já foi removido do cache.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 110.dp)
                ) {
                    items(summary.entries.take(30)) { entry ->
                        Text(
                            text = "• ${entry.relativePath}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (summary.entries.size > 30) {
                        item {
                            Text(
                                text = "... e mais ${summary.entries.size - 30} arquivos",
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = repoName,
                    onValueChange = { repoName = it },
                    label = { Text("Nome do repositório *") },
                    isError = repoName.isBlank() || repoName.contains(' '),
                    singleLine = true,
                    enabled = !isUploading,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                OutlinedTextField(
                    value = repoDescription,
                    onValueChange = { repoDescription = it },
                    label = { Text("Descrição obrigatória *") },
                    isError = repoDescription.isBlank(),
                    enabled = !isUploading,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Repositório privado", style = MaterialTheme.typography.bodyMedium)
                    Switch(
                        checked = isPrivate,
                        onCheckedChange = { isPrivate = it },
                        enabled = !isUploading
                    )
                }

                if (isUploading && progressText != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = progressText,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirmUpload(repoName.trim(), repoDescription.trim(), isPrivate) },
                enabled = !isUploading && isNameValid && isDescValid
            ) {
                Text(if (isUploading) "Enviando..." else "Criar e Enviar")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isUploading
            ) {
                Text("Cancelar")
            }
        }
    )
}
