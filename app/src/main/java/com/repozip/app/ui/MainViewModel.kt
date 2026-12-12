package com.repozip.app.ui

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.repozip.app.data.ArchiveExtractor
import com.repozip.app.data.ClipboardHelper
import com.repozip.app.data.GitHubApiClient
import com.repozip.app.data.TokenStore
import com.repozip.app.model.ExtractedArchiveSummary
import com.repozip.app.model.GitHubRepo
import com.repozip.app.model.GitHubUser
import com.repozip.app.model.RepoCollaborator
import com.repozip.app.model.RepoContentItem
import com.repozip.app.model.RepoRelease
import com.repozip.app.model.RepoWorkflow
import com.repozip.app.model.RepoWorkflowRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface AppScreen {
    data object Login : AppScreen
    data object Home : AppScreen
    data object Settings : AppScreen
    data class Browser(val repo: GitHubRepo, val currentPath: String) : AppScreen
    data class Editor(val repo: GitHubRepo, val filePath: String) : AppScreen
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val tokenStore = TokenStore(application)
    private val api = GitHubApiClient()

    var currentScreen by mutableStateOf<AppScreen>(AppScreen.Login)
        private set

    var user by mutableStateOf<GitHubUser?>(null)
        private set

    var repositories by mutableStateOf<List<GitHubRepo>>(emptyList())
        private set

    var selectedRepoIds by mutableStateOf<Set<Long>>(emptySet())
        private set

    var isLoading by mutableStateOf(false)
        private set

    var authError by mutableStateOf<String?>(null)
        private set

    var statusMessage by mutableStateOf<String?>(null)
        private set

    // Repo details & browser state
    var browserItems by mutableStateOf<List<RepoContentItem>>(emptyList())
        private set
    var repoReadme by mutableStateOf<String?>(null)
        private set
    var repoReleases by mutableStateOf<List<RepoRelease>>(emptyList())
        private set
    var repoWorkflows by mutableStateOf<List<RepoWorkflow>>(emptyList())
        private set
    var repoWorkflowRuns by mutableStateOf<List<RepoWorkflowRun>>(emptyList())
        private set
    var repoCollaborators by mutableStateOf<List<RepoCollaborator>>(emptyList())
        private set

    // Editor state
    var editorContent by mutableStateOf("")
    var editorSha by mutableStateOf("")
        private set

    // Archive import state
    var extractedArchive by mutableStateOf<ExtractedArchiveSummary?>(null)
        private set
    var isExtracting by mutableStateOf(false)
        private set
    var uploadProgressText by mutableStateOf<String?>(null)
        private set
    var uploadProgressFraction by mutableStateOf(0f)
        private set

    init {
        val saved = tokenStore.getToken()
        if (saved != null) {
            verifyAndLogin(saved, isAutoLogin = true)
        }
    }

    fun verifyAndLogin(token: String, isAutoLogin: Boolean = false) {
        val trimmed = token.trim()
        if (trimmed.isEmpty()) {
            authError = "Informe seu Personal Access Token do GitHub."
            return
        }

        viewModelScope.launch {
            isLoading = true
            authError = null
            api.verifyToken(trimmed).onSuccess { ghUser ->
                tokenStore.saveToken(trimmed)
                user = ghUser
                currentScreen = AppScreen.Home
                loadRepositories()
            }.onFailure { err ->
                if (isAutoLogin) {
                    tokenStore.clearToken()
                    currentScreen = AppScreen.Login
                }
                authError = err.message ?: "Não foi possível validar o token."
            }
            isLoading = false
        }
    }

    fun logout() {
        discardExtractedArchive()
        selectedRepoIds = emptySet()
        tokenStore.clearToken()
        user = null
        repositories = emptyList()
        currentScreen = AppScreen.Login
    }

    fun openSettings() {
        currentScreen = AppScreen.Settings
    }

    fun backToHome() {
        currentScreen = AppScreen.Home
    }

    fun updateProfile(
        name: String,
        bio: String,
        company: String,
        location: String,
        blog: String,
        twitterUsername: String
    ) {
        val token = tokenStore.getToken() ?: return
        viewModelScope.launch {
            isLoading = true
            api.updateUserProfile(token, name, bio, company, location, blog, twitterUsername)
                .onSuccess { updated ->
                    user = updated
                    statusMessage = "Perfil atualizado no GitHub!"
                    currentScreen = AppScreen.Home
                }
                .onFailure { err ->
                    statusMessage = err.message ?: "Erro ao atualizar perfil."
                }
            isLoading = false
        }
    }

    fun loadRepositories() {
        val token = tokenStore.getToken() ?: return
        viewModelScope.launch {
            isLoading = true
            api.listRepositories(token).onSuccess { list ->
                repositories = list
                selectedRepoIds = selectedRepoIds.intersect(list.map { it.id }.toSet())
            }.onFailure { err ->
                statusMessage = err.message ?: "Erro ao carregar repositórios."
            }
            isLoading = false
        }
    }

    fun toggleRepoSelection(repoId: Long) {
        selectedRepoIds = if (repoId in selectedRepoIds) {
            selectedRepoIds - repoId
        } else {
            selectedRepoIds + repoId
        }
    }

    fun clearRepoSelection() {
        selectedRepoIds = emptySet()
    }

    fun renameRepository(repo: GitHubRepo, newName: String) {
        val token = tokenStore.getToken() ?: return
        viewModelScope.launch {
            isLoading = true
            api.renameRepository(token, repo.ownerLogin, repo.name, newName).onSuccess {
                selectedRepoIds = emptySet()
                statusMessage = "Repositório renomeado para $newName."
                loadRepositories()
            }.onFailure { err ->
                statusMessage = err.message ?: "Erro ao renomear."
            }
            isLoading = false
        }
    }

    fun toggleArchiveRepository(repo: GitHubRepo) {
        val token = tokenStore.getToken() ?: return
        viewModelScope.launch {
            isLoading = true
            api.setRepositoryArchived(token, repo.ownerLogin, repo.name, !repo.isArchived).onSuccess {
                selectedRepoIds = emptySet()
                statusMessage = if (!repo.isArchived) "Repositório arquivado." else "Repositório desarquivado."
                loadRepositories()
            }.onFailure { err ->
                statusMessage = err.message ?: "Erro ao alterar arquivamento."
            }
            isLoading = false
        }
    }

    fun deleteSelectedRepositories(reposToDelete: List<GitHubRepo>) {
        val token = tokenStore.getToken() ?: return
        if (reposToDelete.isEmpty()) return
        viewModelScope.launch {
            isLoading = true
            var deletedCount = 0
            for (repo in reposToDelete) {
                val res = api.deleteRepository(token, repo.ownerLogin, repo.name)
                if (res.isSuccess) {
                    deletedCount++
                } else {
                    statusMessage = res.exceptionOrNull()?.message ?: "Erro ao apagar ${repo.name}"
                    break
                }
            }
            selectedRepoIds = emptySet()
            if (deletedCount == reposToDelete.size) {
                statusMessage = if (deletedCount == 1) {
                    "Repositório '${reposToDelete.first().name}' apagado."
                } else {
                    "$deletedCount repositórios apagados."
                }
            }
            loadRepositories()
            isLoading = false
        }
    }

    fun openRepository(repo: GitHubRepo, path: String = "") {
        val token = tokenStore.getToken() ?: return
        val isNewRepoOpen = (currentScreen as? AppScreen.Browser)?.repo?.id != repo.id
        currentScreen = AppScreen.Browser(repo, path)
        viewModelScope.launch {
            isLoading = true
            browserItems = emptyList()
            api.listRepoContents(token, repo.ownerLogin, repo.name, path).onSuccess { items ->
                browserItems = items
            }.onFailure { err ->
                statusMessage = err.message ?: "Erro ao listar arquivos."
            }

            if (isNewRepoOpen || path.isEmpty()) {
                api.getReadmeContent(token, repo.ownerLogin, repo.name).onSuccess { readme ->
                    repoReadme = readme
                }
            }
            if (isNewRepoOpen) {
                api.listReleases(token, repo.ownerLogin, repo.name).onSuccess { repoReleases = it }
                api.listWorkflowsAndRuns(token, repo.ownerLogin, repo.name).onSuccess { (wf, runs) ->
                    repoWorkflows = wf
                    repoWorkflowRuns = runs
                }
                api.listCollaborators(token, repo.ownerLogin, repo.name).onSuccess { repoCollaborators = it }
            }
            isLoading = false
        }
    }

    fun createReleaseForRepo(
        repo: GitHubRepo,
        tagName: String,
        releaseName: String,
        bodyText: String,
        isPrerelease: Boolean,
        assetUri: Uri?
    ) {
        val token = tokenStore.getToken() ?: return
        viewModelScope.launch {
            isLoading = true
            var assetName: String? = null
            var assetBytes: ByteArray? = null

            if (assetUri != null) {
                withContext(Dispatchers.IO) {
                    val app = getApplication<Application>()
                    assetName = ArchiveExtractor.resolveFileName(app, assetUri) ?: "release-asset.bin"
                    assetBytes = app.contentResolver.openInputStream(assetUri)?.use { it.readBytes() }
                }
            }

            api.createRelease(
                token = token,
                owner = repo.ownerLogin,
                repo = repo.name,
                tagName = tagName,
                releaseName = releaseName,
                bodyText = bodyText,
                isPrerelease = isPrerelease,
                assetName = assetName,
                assetBytes = assetBytes
            ).onSuccess { created ->
                statusMessage = "Release '${created.tagName}' publicada!"
                api.listReleases(token, repo.ownerLogin, repo.name).onSuccess { repoReleases = it }
            }.onFailure { err ->
                statusMessage = err.message ?: "Erro ao publicar release."
            }
            isLoading = false
        }
    }

    fun navigateUpInBrowser() {
        val screen = currentScreen as? AppScreen.Browser ?: return
        if (screen.currentPath.isEmpty()) {
            currentScreen = AppScreen.Home
        } else {
            val parent = screen.currentPath.substringBeforeLast('/', "")
            openRepository(screen.repo, parent)
        }
    }

    fun openFileEditor(repo: GitHubRepo, filePath: String) {
        val token = tokenStore.getToken() ?: return
        currentScreen = AppScreen.Editor(repo, filePath)
        viewModelScope.launch {
            isLoading = true
            api.getFileContent(token, repo.ownerLogin, repo.name, filePath).onSuccess { (text, sha) ->
                editorContent = text
                editorSha = sha
            }.onFailure { err ->
                statusMessage = err.message ?: "Não foi possível abrir o arquivo."
            }
            isLoading = false
        }
    }

    fun saveEditedFile(commitMessage: String) {
        val token = tokenStore.getToken() ?: return
        val screen = currentScreen as? AppScreen.Editor ?: return
        viewModelScope.launch {
            isLoading = true
            api.updateFileContent(
                token = token,
                owner = screen.repo.ownerLogin,
                repo = screen.repo.name,
                path = screen.filePath,
                newText = editorContent,
                sha = editorSha,
                commitMessage = commitMessage
            ).onSuccess { newSha ->
                editorSha = newSha
                statusMessage = "Alteração salva no GitHub!"
            }.onFailure { err ->
                statusMessage = err.message ?: "Erro ao salvar alterações."
            }
            isLoading = false
        }
    }

    fun navigateBackFromEditor() {
        val screen = currentScreen as? AppScreen.Editor ?: return
        val parent = screen.filePath.substringBeforeLast('/', "")
        openRepository(screen.repo, parent)
    }

    fun handleSelectedArchive(uri: Uri, preferredFormat: String?) {
        viewModelScope.launch {
            isExtracting = true
            discardExtractedArchive()
            val result = ArchiveExtractor.extractFromUri(getApplication(), uri, preferredFormat)
            result.onSuccess { summary ->
                extractedArchive = summary
                statusMessage = "Arquivo ${summary.archiveFormat} descompactado e arquivo original limpo do cache."
            }.onFailure { err ->
                statusMessage = err.message ?: "Erro ao descompactar arquivo."
            }
            isExtracting = false
        }
    }

    fun discardExtractedArchive() {
        extractedArchive?.extractDir?.deleteRecursively()
        extractedArchive = null
        uploadProgressText = null
        uploadProgressFraction = 0f
    }

    fun createRepoAndUploadArchive(repoName: String, repoDescription: String, isPrivate: Boolean) {
        val token = tokenStore.getToken() ?: return
        val summary = extractedArchive ?: return

        viewModelScope.launch {
            isLoading = true
            uploadProgressText = "Criando repositório $repoName..."
            uploadProgressFraction = 0f

            val createResult = api.createRepository(token, repoName, repoDescription, isPrivate)
            createResult.onFailure { err ->
                statusMessage = err.message ?: "Erro ao criar repositório."
                uploadProgressText = null
                isLoading = false
                return@launch
            }

            val createdRepo = createResult.getOrThrow()
            val total = summary.entries.size
            var uploadedCount = 0

            for ((index, entry) in summary.entries.withIndex()) {
                uploadProgressText = "Enviando (${index + 1}/$total): ${entry.relativePath}"
                uploadProgressFraction = (index + 1).toFloat() / total.coerceAtLeast(1)

                val bytes = entry.file.readBytes()
                val uploadRes = api.uploadFileToRepo(
                    token = token,
                    owner = createdRepo.ownerLogin,
                    repo = createdRepo.name,
                    relativePath = entry.relativePath,
                    bytes = bytes,
                    commitMessage = "Importação inicial via RepoZip"
                )
                if (uploadRes.isFailure) {
                    statusMessage = uploadRes.exceptionOrNull()?.message
                        ?: "Erro ao enviar ${entry.relativePath}"
                    break
                }
                uploadedCount++
            }

            discardExtractedArchive()
            isLoading = false

            if (uploadedCount == total) {
                ClipboardHelper.copyText(getApplication(), "Link do repositório", createdRepo.htmlUrl)
                statusMessage = "Repositório '${createdRepo.name}' criado e link copiado!"
                loadRepositories()
            }
        }
    }

    fun showToastMessage(msg: String) {
        statusMessage = msg
    }

    fun clearStatusMessage() {
        statusMessage = null
    }
}
