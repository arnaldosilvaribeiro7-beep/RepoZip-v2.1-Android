package com.repozip.app.model

import java.io.File

data class GitHubUser(
    val login: String,
    val name: String,
    val avatarUrl: String,
    val bio: String,
    val company: String,
    val location: String,
    val blog: String,
    val twitterUsername: String,
    val publicRepos: Int
)

data class GitHubRepo(
    val id: Long,
    val name: String,
    val fullName: String,
    val ownerLogin: String,
    val description: String,
    val isPrivate: Boolean,
    val isArchived: Boolean,
    val language: String,
    val defaultBranch: String,
    val htmlUrl: String,
    val stargazersCount: Int,
    val forksCount: Int,
    val updatedAt: String
)

data class RepoContentItem(
    val name: String,
    val path: String,
    val type: String, // "file" or "dir"
    val size: Long,
    val sha: String,
    val downloadUrl: String
)

data class RepoReleaseAsset(
    val name: String,
    val sizeBytes: Long,
    val downloadUrl: String
)

data class RepoRelease(
    val id: Long,
    val tagName: String,
    val name: String,
    val body: String,
    val isPrerelease: Boolean,
    val publishedAt: String,
    val htmlUrl: String,
    val assets: List<RepoReleaseAsset>
)

data class RepoWorkflow(
    val id: Long,
    val name: String,
    val path: String,
    val state: String
)

data class RepoWorkflowRun(
    val id: Long,
    val name: String,
    val status: String,
    val conclusion: String,
    val branch: String,
    val event: String,
    val createdAt: String,
    val htmlUrl: String
)

data class RepoCollaborator(
    val login: String,
    val avatarUrl: String,
    val roleLabel: String
)

data class ExtractedFileEntry(
    val relativePath: String,
    val file: File,
    val sizeBytes: Long
)

data class ExtractedArchiveSummary(
    val archiveName: String,
    val archiveFormat: String,
    val extractDir: File,
    val entries: List<ExtractedFileEntry>,
    val totalSizeBytes: Long
)
