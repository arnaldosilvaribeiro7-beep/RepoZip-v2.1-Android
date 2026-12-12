package com.repozip.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.repozip.app.ui.AppScreen
import com.repozip.app.ui.MainViewModel
import com.repozip.app.ui.components.CreateRepoFromArchiveDialog
import com.repozip.app.ui.components.FormatPickerBottomSheet
import com.repozip.app.ui.screens.FileEditorScreen
import com.repozip.app.ui.screens.HomeReposScreen
import com.repozip.app.ui.screens.ProfileSettingsScreen
import com.repozip.app.ui.screens.RepoBrowserScreen
import com.repozip.app.ui.screens.TokenLoginScreen
import com.repozip.app.ui.theme.RepoZipTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            RepoZipTheme {
                val viewModel: MainViewModel = viewModel()
                val snackbarHostState = remember { SnackbarHostState() }
                var showFormatSheet by remember { mutableStateOf(false) }
                var selectedFormat by remember { mutableStateOf<String?>(null) }

                val archivePickerLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.OpenDocument()
                ) { uri ->
                    if (uri != null) {
                        viewModel.handleSelectedArchive(uri, selectedFormat)
                    }
                }

                val statusMsg = viewModel.statusMessage
                LaunchedEffect(statusMsg) {
                    if (statusMsg != null) {
                        snackbarHostState.showSnackbar(statusMsg)
                        viewModel.clearStatusMessage()
                    }
                }

                Scaffold(
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (val screen = viewModel.currentScreen) {
                            is AppScreen.Login -> {
                                TokenLoginScreen(
                                    isLoading = viewModel.isLoading,
                                    errorMessage = viewModel.authError,
                                    onVerifyToken = { viewModel.verifyAndLogin(it) }
                                )
                            }
                            is AppScreen.Home -> {
                                HomeReposScreen(
                                    user = viewModel.user,
                                    repositories = viewModel.repositories,
                                    selectedRepoIds = viewModel.selectedRepoIds,
                                    isLoading = viewModel.isLoading,
                                    isExtracting = viewModel.isExtracting,
                                    onRefresh = { viewModel.loadRepositories() },
                                    onSelectRepo = { repo -> viewModel.openRepository(repo) },
                                    onToggleRepoSelection = { id -> viewModel.toggleRepoSelection(id) },
                                    onClearSelection = { viewModel.clearRepoSelection() },
                                    onRenameRepo = { repo, newName -> viewModel.renameRepository(repo, newName) },
                                    onToggleArchiveRepo = { repo -> viewModel.toggleArchiveRepository(repo) },
                                    onDeleteRepos = { list -> viewModel.deleteSelectedRepositories(list) },
                                    onFabClick = { showFormatSheet = true },
                                    onOpenSettings = { viewModel.openSettings() },
                                    onLogout = { viewModel.logout() },
                                    onCopyMessage = { msg -> viewModel.showToastMessage(msg) }
                                )
                            }
                            is AppScreen.Settings -> {
                                val currentUser = viewModel.user
                                if (currentUser != null) {
                                    ProfileSettingsScreen(
                                        user = currentUser,
                                        isLoading = viewModel.isLoading,
                                        onSave = { name, bio, company, location, blog, twitter ->
                                            viewModel.updateProfile(name, bio, company, location, blog, twitter)
                                        },
                                        onBack = { viewModel.backToHome() }
                                    )
                                }
                            }
                            is AppScreen.Browser -> {
                                RepoBrowserScreen(
                                    repo = screen.repo,
                                    currentPath = screen.currentPath,
                                    items = viewModel.browserItems,
                                    readme = viewModel.repoReadme,
                                    releases = viewModel.repoReleases,
                                    workflows = viewModel.repoWorkflows,
                                    workflowRuns = viewModel.repoWorkflowRuns,
                                    collaborators = viewModel.repoCollaborators,
                                    isLoading = viewModel.isLoading,
                                    onNavigateUp = { viewModel.navigateUpInBrowser() },
                                    onOpenFolder = { path -> viewModel.openRepository(screen.repo, path) },
                                    onOpenFile = { path -> viewModel.openFileEditor(screen.repo, path) },
                                    onCreateRelease = { tag, title, body, isPre, uri ->
                                        viewModel.createReleaseForRepo(screen.repo, tag, title, body, isPre, uri)
                                    },
                                    onCopyFeedback = { msg -> viewModel.showToastMessage(msg) }
                                )
                            }
                            is AppScreen.Editor -> {
                                FileEditorScreen(
                                    repo = screen.repo,
                                    filePath = screen.filePath,
                                    content = viewModel.editorContent,
                                    isLoading = viewModel.isLoading,
                                    onContentChange = { viewModel.editorContent = it },
                                    onSaveCommit = { msg -> viewModel.saveEditedFile(msg) },
                                    onCopyFeedback = { msg -> viewModel.showToastMessage(msg) },
                                    onBack = { viewModel.navigateBackFromEditor() }
                                )
                            }
                        }
                    }
                }

                if (showFormatSheet) {
                    FormatPickerBottomSheet(
                        onDismiss = { showFormatSheet = false },
                        onPickFormat = { format ->
                            showFormatSheet = false
                            selectedFormat = format
                            archivePickerLauncher.launch(arrayOf("*/*"))
                        }
                    )
                }

                val archiveSummary = viewModel.extractedArchive
                if (archiveSummary != null) {
                    CreateRepoFromArchiveDialog(
                        summary = archiveSummary,
                        isUploading = viewModel.isLoading,
                        progressText = viewModel.uploadProgressText,
                        progressFraction = viewModel.uploadProgressFraction,
                        onDismiss = { viewModel.discardExtractedArchive() },
                        onConfirmUpload = { name, desc, isPrivate ->
                            viewModel.createRepoAndUploadArchive(name, desc, isPrivate)
                        }
                    )
                }
            }
        }
    }
}
