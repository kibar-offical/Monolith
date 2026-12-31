package com.monolith.app.model

import android.net.Uri

data class GitHubUser(
    val login: String,
    val name: String,
    val publicRepos: Int,
    val privateRepos: Int
)

data class RepoInfo(
    val name: String,
    val fullName: String,
    val owner: String,
    val description: String,
    val isPrivate: Boolean,
    val defaultBranch: String,
    val htmlUrl: String,
    val updatedAt: String
)

data class ApkAsset(
    val id: Long,
    val name: String,
    val sizeBytes: Long,
    val downloadUrl: String,
    val apiAssetUrl: String
)

data class ReleaseInfo(
    val id: Long,
    val tagName: String,
    val name: String,
    val body: String,
    val publishedAt: String,
    val htmlUrl: String,
    val isPrerelease: Boolean,
    val assets: List<ApkAsset>
) {
    val apkAssets: List<ApkAsset>
        get() = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
}

data class WorkflowRun(
    val id: Long,
    val name: String,
    val status: String,       // queued, in_progress, completed
    val conclusion: String,   // success, failure, cancelled, ""
    val htmlUrl: String,
    val createdAt: String,
    val runNumber: Int
)

data class UploadFileItem(
    val uri: Uri?,
    val displayName: String,
    val targetPath: String,
    val bytes: ByteArray? = null
)

data class ApiResult<T>(
    val ok: Boolean,
    val data: T? = null,
    val error: String? = null,
    val httpCode: Int = 0
)

data class RepoContentItem(
    val name: String,
    val path: String,
    val type: String, // "dir" veya "file"
    val size: Long,
    val downloadUrl: String,
    val htmlUrl: String
)
