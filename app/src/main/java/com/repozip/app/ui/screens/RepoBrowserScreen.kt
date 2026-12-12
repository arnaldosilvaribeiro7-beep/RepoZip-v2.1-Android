package com.repozip.app.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NewReleases
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.repozip.app.data.ArchiveExtractor
import com.repozip.app.data.ClipboardHelper
import com.repozip.app.model.GitHubRepo
import com.repozip.app.model.RepoCollaborator
import com.repozip.app.model.RepoContentItem
import com.repozip.app.model.RepoRelease
import com.repozip.app.model.RepoWorkflow
import com.repozip.app.model.RepoWorkflowRun
import com.repozip.app.ui.components.RawCopyChoiceDialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoBrowserScreen(
    repo: GitHubRepo,
    currentPath: String,
    items: List<RepoContentItem>,
    readme: String?,
    releases: List<RepoRelease>,
    workflows: List<RepoWorkflow>,
    workflowRuns: List<RepoWorkflowRun>,
    collaborators: List<RepoCollaborator>,
    isLoading: Boolean,
    onNavigateUp: () -> Unit,
    onOpenFolder: (String) -> Unit,
    onOpenFile: (String) -> Unit,
    onCreateRelease: (tagName: String, releaseName: String, body: String, isPrerelease: Boolean, assetUri: Uri?) -> Unit,
    onCopyFeedback: (String) -> Unit
) {
    BackHandler { onNavigateUp() }
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) }
    var rawDialogTarget by remember { mutableStateOf<RepoContentItem?>(null) }
    var showCreateReleaseDialog by remember { mutableStateOf(false) }

    val tabs = listOf("Código", "Releases", "Actions", "Colaboradores")

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
                navigationIcon = {
                    IconButton(onClick = onNavigateUp) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Voltar")
                    }
                },
                title = {
                    Column {
                        Text(
                            text = repo.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (currentPath.isEmpty()) "/ (${repo.defaultBranch})" else "/$currentPath",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(onClick = {
                        ClipboardHelper.copyText(context, "Link do repositório", repo.htmlUrl)
                        onCopyFeedback("Link do repositório copiado!")
                    }) {
                        Icon(Icons.Default.Link, contentDescription = "Copiar link do repositório")
                    }
                }
            )
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                FloatingActionButton(
                    onClick = { showCreateReleaseDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Nova Release")
                }
            }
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

            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = { Text(title) }
                    )
                }
            }

            when (selectedTab) {
                0 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (items.isEmpty() && !isLoading) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 24.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("Pasta vazia.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        } else {
                            items(items, key = { it.path }) { item ->
                                val isDir = item.type == "dir"
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (isDir) onOpenFolder(item.path) else onOpenFile(item.path)
                                        },
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isDir) Icons.Default.Folder else Icons.Default.Description,
                                            contentDescription = null,
                                            tint = if (isDir) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.bodyMedium)
                                            if (!isDir) {
                                                Text(
                                                    text = "${item.size} bytes",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                        if (!isDir) {
                                            IconButton(onClick = { rawDialogTarget = item }) {
                                                Icon(
                                                    imageVector = Icons.Default.ContentCopy,
                                                    contentDescription = "Copiar Raw",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (currentPath.isEmpty() && !readme.isNullOrBlank()) {
                            item {
                                Spacer(modifier = Modifier.height(10.dp))
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(16.dp)) {
                                        Text(
                                            text = "README.md",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = readme,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    if (releases.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text("Nenhuma release publicada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Toque no botão + abaixo para publicar uma release.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 88.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(releases, key = { it.id }) { rel ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Icon(Icons.Default.NewReleases, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(rel.name, style = MaterialTheme.typography.titleMedium)
                                            }
                                            AssistChip(onClick = {}, label = { Text(rel.tagName) })
                                        }
                                        if (rel.publishedAt.isNotBlank()) {
                                            Text(
                                                text = "Publicado em ${rel.publishedAt}",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        if (rel.body.isNotBlank()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text(rel.body, style = MaterialTheme.typography.bodyMedium)
                                        }
                                        if (rel.assets.isNotEmpty()) {
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Text("Arquivos da Release:", style = MaterialTheme.typography.labelMedium)
                                            rel.assets.forEach { asset ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text(
                                                        text = "• ${asset.name} (${asset.sizeBytes / 1024} KB)",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        modifier = Modifier.weight(1f)
                                                    )
                                                    IconButton(onClick = {
                                                        ClipboardHelper.copyText(context, asset.name, asset.downloadUrl)
                                                        onCopyFeedback("Link de ${asset.name} copiado!")
                                                    }) {
                                                        Icon(Icons.Default.Link, contentDescription = "Copiar link", modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (workflows.isNotEmpty()) {
                            item {
                                Text("Workflows (${workflows.size})", style = MaterialTheme.typography.titleMedium)
                            }
                            items(workflows, key = { it.id }) { wf ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(wf.name, style = MaterialTheme.typography.bodyMedium)
                                            Text(wf.path, style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
                                        }
                                        AssistChip(onClick = {}, label = { Text(wf.state) })
                                    }
                                }
                            }
                        }

                        item {
                            Spacer(modifier = Modifier.height(4.dp))
                            Text("Execuções Recentes (${workflowRuns.size})", style = MaterialTheme.typography.titleMedium)
                        }

                        if (workflowRuns.isEmpty()) {
                            item {
                                Text("Nenhuma execução de Action encontrada.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        } else {
                            items(workflowRuns, key = { it.id }) { run ->
                                val statusIcon = when (run.conclusion) {
                                    "success" -> Icons.Default.CheckCircle to Color(0xFF1A7F37)
                                    "failure" -> Icons.Default.Error to MaterialTheme.colorScheme.error
                                    else -> Icons.Default.Schedule to MaterialTheme.colorScheme.primary
                                }
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(statusIcon.first, contentDescription = null, tint = statusIcon.second)
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(run.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = "${run.branch} • ${run.event} • ${run.conclusion.ifBlank { run.status }} (${run.createdAt})",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = {
                                            ClipboardHelper.copyText(context, "Action Run", run.htmlUrl)
                                            onCopyFeedback("Link da execução copiado!")
                                        }) {
                                            Icon(Icons.Default.Link, contentDescription = "Copiar link", modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    if (collaborators.isEmpty()) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("Nenhum colaborador encontrado.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(collaborators, key = { it.login }) { collab ->
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        AsyncImage(
                                            model = collab.avatarUrl,
                                            contentDescription = collab.login,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(38.dp)
                                                .clip(CircleShape)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column {
                                            Text("@${collab.login}", style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                text = collab.roleLabel,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val rawItem = rawDialogTarget
    if (rawItem != null) {
        val rawUrl = rawItem.downloadUrl.ifBlank {
            ClipboardHelper.buildRawUrl(repo.ownerLogin, repo.name, repo.defaultBranch, rawItem.path)
        }
        RawCopyChoiceDialog(
            fileName = rawItem.name,
            rawUrl = rawUrl,
            rawContent = null,
            onDismiss = { rawDialogTarget = null },
            onCopied = { msg ->
                rawDialogTarget = null
                onCopyFeedback(msg)
            }
        )
    }

    if (showCreateReleaseDialog) {
        CreateReleaseDialog(
            onDismiss = { showCreateReleaseDialog = false },
            onPublish = { tag, title, notes, isPre, assetUri ->
                showCreateReleaseDialog = false
                onCreateRelease(tag, title, notes, isPre, assetUri)
            }
        )
    }
}

@Composable
private fun CreateReleaseDialog(
    onDismiss: () -> Unit,
    onPublish: (tagName: String, releaseName: String, body: String, isPrerelease: Boolean, assetUri: Uri?) -> Unit
) {
    val context = LocalContext.current
    var tagName by remember { mutableStateOf("v1.0.0") }
    var releaseName by remember { mutableStateOf("") }
    var releaseBody by remember { mutableStateOf("") }
    var isPrerelease by remember { mutableStateOf(false) }
    var selectedAssetUri by remember { mutableStateOf<Uri?>(null) }
    var selectedAssetName by remember { mutableStateOf<String?>(null) }

    val assetPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            selectedAssetUri = uri
            selectedAssetName = ArchiveExtractor.resolveFileName(context, uri) ?: "arquivo_anexo"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nova Release") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = tagName,
                    onValueChange = { tagName = it },
                    label = { Text("Tag (ex: v1.0.0) *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = releaseName,
                    onValueChange = { releaseName = it },
                    label = { Text("Título da Release *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = releaseBody,
                    onValueChange = { releaseBody = it },
                    label = { Text("Notas / Descrição") },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { assetPicker.launch(arrayOf("*/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.AttachFile, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(selectedAssetName ?: "Anexar arquivo (APK, ZIP, etc.)")
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Pré-release", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isPrerelease, onCheckedChange = { isPrerelease = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onPublish(tagName.trim(), releaseName.trim(), releaseBody, isPrerelease, selectedAssetUri) },
                enabled = tagName.isNotBlank() && releaseName.isNotBlank()
            ) {
                Text("Publicar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}
