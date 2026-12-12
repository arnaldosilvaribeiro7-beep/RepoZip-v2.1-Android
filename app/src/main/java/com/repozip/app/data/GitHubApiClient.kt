package com.repozip.app.data

import android.util.Base64
import com.repozip.app.model.GitHubRepo
import com.repozip.app.model.GitHubUser
import com.repozip.app.model.RepoCollaborator
import com.repozip.app.model.RepoContentItem
import com.repozip.app.model.RepoRelease
import com.repozip.app.model.RepoReleaseAsset
import com.repozip.app.model.RepoWorkflow
import com.repozip.app.model.RepoWorkflowRun
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

class GitHubApiClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val binaryMediaType = "application/octet-stream".toMediaType()

    private fun buildRequest(url: String, token: String): Request.Builder {
        return Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
    }

    private fun cleanOpt(json: JSONObject, key: String): String {
        val v = json.optString(key, "")
        return if (v == "null") "" else v
    }

    private fun parseUser(json: JSONObject): GitHubUser {
        val login = json.optString("login")
        return GitHubUser(
            login = login,
            name = cleanOpt(json, "name").ifBlank { login },
            avatarUrl = cleanOpt(json, "avatar_url"),
            bio = cleanOpt(json, "bio"),
            company = cleanOpt(json, "company"),
            location = cleanOpt(json, "location"),
            blog = cleanOpt(json, "blog"),
            twitterUsername = cleanOpt(json, "twitter_username"),
            publicRepos = json.optInt("public_repos", 0)
        )
    }

    private fun parseRepo(obj: JSONObject): GitHubRepo {
        val owner = obj.getJSONObject("owner")
        return GitHubRepo(
            id = obj.getLong("id"),
            name = obj.getString("name"),
            fullName = obj.getString("full_name"),
            ownerLogin = owner.getString("login"),
            description = cleanOpt(obj, "description"),
            isPrivate = obj.optBoolean("private", false),
            isArchived = obj.optBoolean("archived", false),
            language = cleanOpt(obj, "language"),
            defaultBranch = obj.optString("default_branch", "main"),
            htmlUrl = cleanOpt(obj, "html_url").ifBlank {
                "https://github.com/${obj.getString("full_name")}"
            },
            stargazersCount = obj.optInt("stargazers_count", 0),
            forksCount = obj.optInt("forks_count", 0),
            updatedAt = cleanOpt(obj, "updated_at").take(10)
        )
    }

    suspend fun verifyToken(token: String): Result<GitHubUser> = withContext(Dispatchers.IO) {
        try {
            val request = buildRequest("https://api.github.com/user", token).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    val msg = parseErrorMessage(body, "Token inválido ou sem permissão (${response.code})")
                    return@withContext Result.failure(IOException(msg))
                }
                Result.success(parseUser(JSONObject(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        token: String,
        name: String,
        bio: String,
        company: String,
        location: String,
        blog: String,
        twitterUsername: String
    ): Result<GitHubUser> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("bio", bio.trim())
                put("company", company.trim())
                put("location", location.trim())
                put("blog", blog.trim())
                put("twitter_username", twitterUsername.trim())
            }
            val request = buildRequest("https://api.github.com/user", token)
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao atualizar perfil")))
                }
                Result.success(parseUser(JSONObject(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listRepositories(token: String): Result<List<GitHubRepo>> = withContext(Dispatchers.IO) {
        try {
            val request = buildRequest(
                "https://api.github.com/user/repos?sort=updated&per_page=100&affiliation=owner,collaborator",
                token
            ).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao listar repositórios")))
                }
                val arr = JSONArray(body)
                val list = mutableListOf<GitHubRepo>()
                for (i in 0 until arr.length()) {
                    list.add(parseRepo(arr.getJSONObject(i)))
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun renameRepository(
        token: String,
        owner: String,
        repo: String,
        newName: String
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply { put("name", newName.trim()) }
            val request = buildRequest("https://api.github.com/repos/$owner/$repo", token)
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao renomear repositório")))
                }
                Result.success(parseRepo(JSONObject(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setRepositoryArchived(
        token: String,
        owner: String,
        repo: String,
        archived: Boolean
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply { put("archived", archived) }
            val request = buildRequest("https://api.github.com/repos/$owner/$repo", token)
                .patch(payload.toString().toRequestBody(jsonMediaType))
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao arquivar repositório")))
                }
                Result.success(parseRepo(JSONObject(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteRepository(
        token: String,
        owner: String,
        repo: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val request = buildRequest("https://api.github.com/repos/$owner/$repo", token)
                .delete()
                .build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(parseErrorMessage(body, "Erro ao apagar $repo (verifique permissão delete_repo)"))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listRepoContents(
        token: String,
        owner: String,
        repo: String,
        path: String
    ): Result<List<RepoContentItem>> = withContext(Dispatchers.IO) {
        try {
            val encodedPath = encodePathSegments(path)
            val url = if (encodedPath.isEmpty()) {
                "https://api.github.com/repos/$owner/$repo/contents"
            } else {
                "https://api.github.com/repos/$owner/$repo/contents/$encodedPath"
            }
            val request = buildRequest(url, token).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (response.code == 404) {
                    return@withContext Result.success(emptyList())
                }
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao abrir pasta")))
                }
                val arr = JSONArray(body)
                val items = mutableListOf<RepoContentItem>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    items.add(
                        RepoContentItem(
                            name = obj.getString("name"),
                            path = obj.getString("path"),
                            type = obj.getString("type"),
                            size = obj.optLong("size", 0L),
                            sha = obj.optString("sha", ""),
                            downloadUrl = cleanOpt(obj, "download_url")
                        )
                    )
                }
                val sorted = items.sortedWith(compareBy<RepoContentItem> { it.type != "dir" }.thenBy { it.name.lowercase() })
                Result.success(sorted)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getReadmeContent(
        token: String,
        owner: String,
        repo: String
    ): Result<String?> = withContext(Dispatchers.IO) {
        try {
            val request = buildRequest("https://api.github.com/repos/$owner/$repo/readme", token).get().build()
            client.newCall(request).execute().use { response ->
                if (response.code == 404) return@withContext Result.success(null)
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) return@withContext Result.success(null)
                val obj = JSONObject(body)
                val rawBase64 = obj.optString("content", "").replace("\n", "")
                val decoded = if (rawBase64.isNotEmpty()) {
                    String(Base64.decode(rawBase64, Base64.DEFAULT), Charsets.UTF_8)
                } else null
                Result.success(decoded)
            }
        } catch (_: Exception) {
            Result.success(null)
        }
    }

    suspend fun listReleases(
        token: String,
        owner: String,
        repo: String
    ): Result<List<RepoRelease>> = withContext(Dispatchers.IO) {
        try {
            val request = buildRequest("https://api.github.com/repos/$owner/$repo/releases?per_page=30", token).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao buscar releases")))
                }
                val arr = JSONArray(body)
                val list = mutableListOf<RepoRelease>()
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val assetsArr = obj.optJSONArray("assets") ?: JSONArray()
                    val assets = mutableListOf<RepoReleaseAsset>()
                    for (j in 0 until assetsArr.length()) {
                        val a = assetsArr.getJSONObject(j)
                        assets.add(
                            RepoReleaseAsset(
                                name = a.getString("name"),
                                sizeBytes = a.optLong("size", 0L),
                                downloadUrl = a.getString("browser_download_url")
                            )
                        )
                    }
                    list.add(
                        RepoRelease(
                            id = obj.getLong("id"),
                            tagName = obj.getString("tag_name"),
                            name = cleanOpt(obj, "name").ifBlank { obj.getString("tag_name") },
                            body = cleanOpt(obj, "body"),
                            isPrerelease = obj.optBoolean("prerelease", false),
                            publishedAt = cleanOpt(obj, "published_at").take(10),
                            htmlUrl = cleanOpt(obj, "html_url"),
                            assets = assets
                        )
                    )
                }
                Result.success(list)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createRelease(
        token: String,
        owner: String,
        repo: String,
        tagName: String,
        releaseName: String,
        bodyText: String,
        isPrerelease: Boolean,
        assetName: String?,
        assetBytes: ByteArray?
    ): Result<RepoRelease> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("tag_name", tagName.trim())
                put("name", releaseName.trim())
                put("body", bodyText.trim())
                put("draft", false)
                put("prerelease", isPrerelease)
            }
            val request = buildRequest("https://api.github.com/repos/$owner/$repo/releases", token)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val respBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(respBody, "Erro ao criar release")))
                }
                val obj = JSONObject(respBody)
                val uploadUrlTemplate = obj.optString("upload_url", "")
                val assets = mutableListOf<RepoReleaseAsset>()

                if (assetName != null && assetBytes != null && uploadUrlTemplate.isNotBlank()) {
                    val baseUploadUrl = uploadUrlTemplate.substringBefore("{")
                    val encodedAsset = URLEncoder.encode(assetName, "UTF-8").replace("+", "%20")
                    val assetReq = buildRequest("$baseUploadUrl?name=$encodedAsset", token)
                        .post(assetBytes.toRequestBody(binaryMediaType))
                        .build()
                    client.newCall(assetReq).execute().use { assetResp ->
                        val assetBody = assetResp.body?.string().orEmpty()
                        if (!assetResp.isSuccessful) {
                            return@withContext Result.failure(
                                IOException(parseErrorMessage(assetBody, "Release criada, mas falha ao enviar arquivo $assetName"))
                            )
                        }
                        val aObj = JSONObject(assetBody)
                        assets.add(
                            RepoReleaseAsset(
                                name = aObj.getString("name"),
                                sizeBytes = aObj.optLong("size", 0L),
                                downloadUrl = aObj.getString("browser_download_url")
                            )
                        )
                    }
                }

                Result.success(
                    RepoRelease(
                        id = obj.getLong("id"),
                        tagName = obj.getString("tag_name"),
                        name = cleanOpt(obj, "name").ifBlank { obj.getString("tag_name") },
                        body = cleanOpt(obj, "body"),
                        isPrerelease = obj.optBoolean("prerelease", false),
                        publishedAt = cleanOpt(obj, "published_at").take(10),
                        htmlUrl = cleanOpt(obj, "html_url"),
                        assets = assets
                    )
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listWorkflowsAndRuns(
        token: String,
        owner: String,
        repo: String
    ): Result<Pair<List<RepoWorkflow>, List<RepoWorkflowRun>>> = withContext(Dispatchers.IO) {
        try {
            val wfReq = buildRequest("https://api.github.com/repos/$owner/$repo/actions/workflows", token).get().build()
            val workflows = mutableListOf<RepoWorkflow>()
            client.newCall(wfReq).execute().use { response ->
                if (response.isSuccessful) {
                    val arr = JSONObject(response.body?.string().orEmpty()).optJSONArray("workflows") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val w = arr.getJSONObject(i)
                        workflows.add(
                            RepoWorkflow(
                                id = w.getLong("id"),
                                name = w.getString("name"),
                                path = w.getString("path"),
                                state = w.optString("state", "active")
                            )
                        )
                    }
                }
            }

            val runsReq = buildRequest("https://api.github.com/repos/$owner/$repo/actions/runs?per_page=25", token).get().build()
            val runs = mutableListOf<RepoWorkflowRun>()
            client.newCall(runsReq).execute().use { response ->
                if (response.isSuccessful) {
                    val arr = JSONObject(response.body?.string().orEmpty()).optJSONArray("workflow_runs") ?: JSONArray()
                    for (i in 0 until arr.length()) {
                        val r = arr.getJSONObject(i)
                        runs.add(
                            RepoWorkflowRun(
                                id = r.getLong("id"),
                                name = cleanOpt(r, "display_title").ifBlank { cleanOpt(r, "name") },
                                status = cleanOpt(r, "status"),
                                conclusion = cleanOpt(r, "conclusion"),
                                branch = cleanOpt(r, "head_branch"),
                                event = cleanOpt(r, "event"),
                                createdAt = cleanOpt(r, "created_at").take(10),
                                htmlUrl = cleanOpt(r, "html_url")
                            )
                        )
                    }
                }
            }
            Result.success(workflows to runs)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun listCollaborators(
        token: String,
        owner: String,
        repo: String
    ): Result<List<RepoCollaborator>> = withContext(Dispatchers.IO) {
        try {
            val collabReq = buildRequest("https://api.github.com/repos/$owner/$repo/collaborators?per_page=50", token).get().build()
            client.newCall(collabReq).execute().use { response ->
                if (response.isSuccessful) {
                    val arr = JSONArray(response.body?.string().orEmpty())
                    val list = mutableListOf<RepoCollaborator>()
                    for (i in 0 until arr.length()) {
                        val c = arr.getJSONObject(i)
                        val roleName = cleanOpt(c, "role_name").ifBlank { "colaborador" }
                        list.add(
                            RepoCollaborator(
                                login = c.getString("login"),
                                avatarUrl = cleanOpt(c, "avatar_url"),
                                roleLabel = roleName
                            )
                        )
                    }
                    return@withContext Result.success(list)
                }
            }

            val contribReq = buildRequest("https://api.github.com/repos/$owner/$repo/contributors?per_page=50", token).get().build()
            client.newCall(contribReq).execute().use { response ->
                if (response.isSuccessful) {
                    val arr = JSONArray(response.body?.string().orEmpty())
                    val list = mutableListOf<RepoCollaborator>()
                    for (i in 0 until arr.length()) {
                        val c = arr.getJSONObject(i)
                        val count = c.optInt("contributions", 0)
                        list.add(
                            RepoCollaborator(
                                login = c.getString("login"),
                                avatarUrl = cleanOpt(c, "avatar_url"),
                                roleLabel = "$count contribuições"
                            )
                        )
                    }
                    return@withContext Result.success(list)
                }
            }
            Result.success(emptyList())
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun getFileContent(
        token: String,
        owner: String,
        repo: String,
        path: String
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        try {
            val encodedPath = encodePathSegments(path)
            val request = buildRequest(
                "https://api.github.com/repos/$owner/$repo/contents/$encodedPath",
                token
            ).get().build()
            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao ler arquivo")))
                }
                val obj = JSONObject(body)
                val sha = obj.getString("sha")
                val rawBase64 = obj.optString("content", "").replace("\n", "")
                val decoded = if (rawBase64.isNotEmpty()) {
                    String(Base64.decode(rawBase64, Base64.DEFAULT), Charsets.UTF_8)
                } else {
                    ""
                }
                Result.success(decoded to sha)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateFileContent(
        token: String,
        owner: String,
        repo: String,
        path: String,
        newText: String,
        sha: String,
        commitMessage: String
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val encodedPath = encodePathSegments(path)
            val base64Content = Base64.encodeToString(newText.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
            val payload = JSONObject().apply {
                put("message", commitMessage.ifBlank { "Atualiza $path via RepoZip" })
                put("content", base64Content)
                put("sha", sha)
            }
            val request = buildRequest(
                "https://api.github.com/repos/$owner/$repo/contents/$encodedPath",
                token
            ).put(payload.toString().toRequestBody(jsonMediaType)).build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao salvar arquivo")))
                }
                val newSha = JSONObject(body).getJSONObject("content").getString("sha")
                Result.success(newSha)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun createRepository(
        token: String,
        name: String,
        description: String,
        isPrivate: Boolean
    ): Result<GitHubRepo> = withContext(Dispatchers.IO) {
        try {
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("description", description.trim())
                put("private", isPrivate)
                put("auto_init", false)
            }
            val request = buildRequest("https://api.github.com/user/repos", token)
                .post(payload.toString().toRequestBody(jsonMediaType))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(IOException(parseErrorMessage(body, "Erro ao criar repositório")))
                }
                Result.success(parseRepo(JSONObject(body)))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun uploadFileToRepo(
        token: String,
        owner: String,
        repo: String,
        relativePath: String,
        bytes: ByteArray,
        commitMessage: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val encodedPath = encodePathSegments(relativePath)
            val base64Content = Base64.encodeToString(bytes, Base64.NO_WRAP)
            val payload = JSONObject().apply {
                put("message", commitMessage)
                put("content", base64Content)
            }
            val request = buildRequest(
                "https://api.github.com/repos/$owner/$repo/contents/$encodedPath",
                token
            ).put(payload.toString().toRequestBody(jsonMediaType)).build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException(parseErrorMessage(body, "Falha ao enviar $relativePath (${response.code})"))
                    )
                }
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun encodePathSegments(path: String): String {
        if (path.isBlank()) return ""
        return path.split("/")
            .filter { it.isNotEmpty() }
            .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
    }

    private fun parseErrorMessage(body: String, fallback: String): String {
        return try {
            val obj = JSONObject(body)
            obj.optString("message").takeIf { it.isNotBlank() } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }
}
