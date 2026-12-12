package com.repozip.app.ui.screens

import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.repozip.app.data.ClipboardHelper
import com.repozip.app.model.GitHubRepo
import com.repozip.app.ui.components.RawCopyChoiceDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FileEditorScreen(
    repo: GitHubRepo,
    filePath: String,
    content: String,
    isLoading: Boolean,
    onContentChange: (String) -> Unit,
    onSaveCommit: (String) -> Unit,
    onCopyFeedback: (String) -> Unit,
    onBack: () -> Unit
) {
    BackHandler { onBack() }
    var showCommitDialog by remember { mutableStateOf(false) }
    var showRawDialog by remember { mutableStateOf(false) }
    var showPreview by remember { mutableStateOf(false) }
    var commitMessage by remember { mutableStateOf("Atualiza $filePath") }

    val lowerName = filePath.lowercase()
    val isPreviewable = lowerName.endsWith(".html") ||
        lowerName.endsWith(".htm") ||
        lowerName.endsWith(".svg") ||
        lowerName.endsWith(".md") ||
        lowerName.endsWith(".markdown")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                title = {
                    Text(
                        text = filePath.substringAfterLast('/'),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                actions = {
                    if (isPreviewable) {
                        IconButton(onClick = { showPreview = !showPreview }) {
                            Icon(
                                imageVector = if (showPreview) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showPreview) "Voltar ao código" else "Pré-visualizar"
                            )
                        }
                    }
                    IconButton(onClick = { showRawDialog = true }) {
                        Icon(Icons.Default.ContentCopy, contentDescription = "Copiar Raw")
                    }
                    IconButton(
                        onClick = { showCommitDialog = true },
                        enabled = !isLoading
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Salvar no GitHub")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (showPreview && isPreviewable) {
                val htmlPayload = remember(content, lowerName) {
                    if (lowerName.endsWith(".md") || lowerName.endsWith(".markdown")) {
                        val escaped = content
                            .replace("&", "&amp;")
                            .replace("<", "&lt;")
                            .replace(">", "&gt;")
                            .replace("\n", "<br/>")
                        "<html><body style='font-family:sans-serif;padding:16px;line-height:1.5;color:#1F2328;'>$escaped</body></html>"
                    } else if (lowerName.endsWith(".svg")) {
                        "<html><body style='margin:0;padding:16px;display:flex;justify-content:center;'>$content</body></html>"
                    } else {
                        content
                    }
                }

                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewClient = WebViewClient()
                            settings.javaScriptEnabled = true
                            settings.allowFileAccess = false
                        }
                    },
                    update = { webView ->
                        webView.loadDataWithBaseURL(null, htmlPayload, "text/html", "UTF-8", null)
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                OutlinedTextField(
                    value = content,
                    onValueChange = onContentChange,
                    textStyle = TextStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        lineHeight = 19.sp
                    ),
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                )
            }
        }
    }

    if (showCommitDialog) {
        AlertDialog(
            onDismissRequest = { showCommitDialog = false },
            title = { Text("Salvar alteração") },
            text = {
                Column {
                    Text("Mensagem do commit:")
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = commitMessage,
                        onValueChange = { commitMessage = it },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCommitDialog = false
                        onSaveCommit(commitMessage)
                    }
                ) {
                    Text("Enviar Commit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCommitDialog = false }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (showRawDialog) {
        val rawUrl = ClipboardHelper.buildRawUrl(repo.ownerLogin, repo.name, repo.defaultBranch, filePath)
        RawCopyChoiceDialog(
            fileName = filePath.substringAfterLast('/'),
            rawUrl = rawUrl,
            rawContent = content,
            onDismiss = { showRawDialog = false },
            onCopied = { msg ->
                showRawDialog = false
                onCopyFeedback(msg)
            }
        )
    }
}
