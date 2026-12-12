package com.repozip.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.repozip.app.data.ClipboardHelper
import com.repozip.app.model.GitHubRepo
import com.repozip.app.model.GitHubUser

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun HomeReposScreen(
    user: GitHubUser?,
    repositories: List<GitHubRepo>,
    selectedRepoIds: Set<Long>,
    isLoading: Boolean,
    isExtracting: Boolean,
    onRefresh: () -> Unit,
    onSelectRepo: (GitHubRepo) -> Unit,
    onToggleRepoSelection: (Long) -> Unit,
    onClearSelection: () -> Unit,
    onRenameRepo: (GitHubRepo, String) -> Unit,
    onToggleArchiveRepo: (GitHubRepo) -> Unit,
    onDeleteRepos: (List<GitHubRepo>) -> Unit,
    onFabClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onLogout: () -> Unit,
    onCopyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var searchQuery by remember { mutableStateOf("") }
    var showAccountDialog by remember { mutableStateOf(false) }
    var repoMenuTarget by remember { mutableStateOf<GitHubRepo?>(null) }
    var renameTarget by remember { mutableStateOf<GitHubRepo?>(null) }
    var renameText by remember { mutableStateOf("") }
    var deleteConfirmTargets by remember { mutableStateOf<List<GitHubRepo>>(emptyList()) }

    val inSelectionMode = selectedRepoIds.isNotEmpty()
    val selectedRepos = remember(repositories, selectedRepoIds) {
        repositories.filter { it.id in selectedRepoIds }
    }

    val filteredRepos = remember(repositories, searchQuery) {
        if (searchQuery.isBlank()) repositories
        else repositories.filter {
            it.name.contains(searchQuery, ignoreCase = true) ||
                it.description.contains(searchQuery, ignoreCase = true)
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    if (inSelectionMode) {
                        IconButton(onClick = onClearSelection) {
                            Icon(Icons.Default.Close, contentDescription = "Cancelar seleção")
                        }
                    }
                },
                title = {
                    Text(
                        text = if (inSelectionMode) "${selectedRepoIds.size} selecionado(s)" else "Repositórios",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                actions = {
                    if (!inSelectionMode) {
                        IconButton(onClick = onRefresh) {
                            Icon(Icons.Default.Refresh, contentDescription = "Atualizar")
                        }
                    }
                    if (user != null) {
                        Surface(
                            onClick = { showAccountDialog = true },
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 10.dp, end = 6.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Text(
                                    text = user.login,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                AsyncImage(
                                    model = user.avatarUrl,
                                    contentDescription = "Avatar de ${user.login}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .clip(CircleShape)
                                )
                            }
                        }
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onFabClick,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            ) {
                Icon(Icons.Default.Add, contentDescription = "Importar arquivo compactado")
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (isLoading || isExtracting) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (inSelectionMode) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Toque para selecionar mais",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selectedRepos.size == 1) {
                                val single = selectedRepos.first()
                                IconButton(onClick = {
                                    renameTarget = single
                                    renameText = single.name
                                }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Renomear")
                                }
                                IconButton(onClick = { onToggleArchiveRepo(single) }) {
                                    Icon(Icons.Default.Archive, contentDescription = "Arquivar")
                                }
                            }
                            IconButton(onClick = { deleteConfirmTargets = selectedRepos }) {
                                Icon(
                                    Icons.Default.Delete,
                                    contentDescription = "Apagar selecionados",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Buscar repositório...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
            )

            if (filteredRepos.isEmpty() && !isLoading) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.FolderZip,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(48.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Nenhum repositório encontrado.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredRepos, key = { it.id }) { repo ->
                        val isSelected = repo.id in selectedRepoIds
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .combinedClickable(
                                    onClick = {
                                        if (inSelectionMode) onToggleRepoSelection(repo.id)
                                        else onSelectRepo(repo)
                                    },
                                    onLongClick = { onToggleRepoSelection(repo.id) }
                                ),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                                else MaterialTheme.colorScheme.surface
                            ),
                            border = if (isSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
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
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .padding(end = 4.dp)
                                            )
                                        }
                                        Text(
                                            text = repo.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.primary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = if (repo.isPrivate) Icons.Default.Lock else Icons.Default.Public,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Box {
                                            IconButton(
                                                onClick = { repoMenuTarget = repo },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.MoreVert,
                                                    contentDescription = "Opções do repositório",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            DropdownMenu(
                                                expanded = repoMenuTarget?.id == repo.id,
                                                onDismissRequest = { repoMenuTarget = null }
                                            ) {
                                                DropdownMenuItem(
                                                    text = { Text("Copiar link") },
                                                    leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
                                                    onClick = {
                                                        repoMenuTarget = null
                                                        ClipboardHelper.copyText(context, "Repo", repo.htmlUrl)
                                                        onCopyMessage("Link copiado!")
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Renomear") },
                                                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                                                    onClick = {
                                                        repoMenuTarget = null
                                                        renameTarget = repo
                                                        renameText = repo.name
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text(if (repo.isArchived) "Desarquivar" else "Arquivar") },
                                                    leadingIcon = { Icon(Icons.Default.Archive, contentDescription = null) },
                                                    onClick = {
                                                        repoMenuTarget = null
                                                        onToggleArchiveRepo(repo)
                                                    }
                                                )
                                                DropdownMenuItem(
                                                    text = { Text("Apagar", color = MaterialTheme.colorScheme.error) },
                                                    leadingIcon = {
                                                        Icon(
                                                            Icons.Default.Delete,
                                                            contentDescription = null,
                                                            tint = MaterialTheme.colorScheme.error
                                                        )
                                                    },
                                                    onClick = {
                                                        repoMenuTarget = null
                                                        deleteConfirmTargets = listOf(repo)
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                if (repo.description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = repo.description,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (repo.isArchived) {
                                        AssistChip(onClick = {}, label = { Text("Arquivado") })
                                    }
                                    if (repo.language.isNotBlank()) {
                                        AssistChip(
                                            onClick = { onSelectRepo(repo) },
                                            label = { Text(repo.language) }
                                        )
                                    }
                                    if (repo.updatedAt.isNotBlank()) {
                                        Text(
                                            text = "Atualizado em ${repo.updatedAt}",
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

    if (showAccountDialog && user != null) {
        AlertDialog(
            onDismissRequest = { showAccountDialog = false },
            title = { Text("Conta Conectada") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Nome: ${user.name}")
                    Text("Usuário: @${user.login}")
                    if (user.bio.isNotBlank()) Text("Bio: ${user.bio}")
                    Text("Repositórios públicos: ${user.publicRepos}")
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            showAccountDialog = false
                            onOpenSettings()
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Configurações")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAccountDialog = false }) {
                    Text("Fechar")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showAccountDialog = false
                        onLogout()
                    }
                ) {
                    Text("Sair / Trocar Token", color = MaterialTheme.colorScheme.error)
                }
            }
        )
    }

    val rTarget = renameTarget
    if (rTarget != null) {
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Renomear repositório") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Novo nome") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val target = rTarget
                        renameTarget = null
                        onRenameRepo(target, renameText.trim())
                    },
                    enabled = renameText.isNotBlank() && !renameText.contains(' ')
                ) {
                    Text("Renomear")
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    if (deleteConfirmTargets.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = { deleteConfirmTargets = emptyList() },
            title = { Text("Apagar repositório(s)?") },
            text = {
                val names = deleteConfirmTargets.joinToString(", ") { it.name }
                Text("Essa ação é permanente no GitHub e apagará: $names")
            },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        val targets = deleteConfirmTargets
                        deleteConfirmTargets = emptyList()
                        onDeleteRepos(targets)
                    }
                ) {
                    Text("Apagar")
                }
            },
            dismissButton = {
                TextButton(onClick = { deleteConfirmTargets = emptyList() }) {
                    Text("Cancelar")
                }
            }
        )
    }
}
