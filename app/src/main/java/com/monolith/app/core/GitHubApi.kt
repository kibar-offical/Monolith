package com.monolith.app.core

import android.util.Base64
import com.monolith.app.model.ApiResult
import com.monolith.app.model.ApkAsset
import com.monolith.app.model.GitHubUser
import com.monolith.app.model.ReleaseInfo
import com.monolith.app.model.RepoContentItem
import com.monolith.app.model.RepoInfo
import com.monolith.app.model.WorkflowRun
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.io.ByteArrayOutputStream
import java.net.URL
import java.util.zip.ZipInputStream
import java.net.URLEncoder

/**
 * Sıfır harici bağımlılık: saf HttpURLConnection + org.json ile GitHub REST API istemcisi.
 * Hem açık hem de gizli (Private) repolardan token ile APK indirmeyi destekler.
 */
class GitHubApi(private val tokenProvider: () -> String?) {

    companion object {
        private const val BASE = "https://api.github.com"
        private const val API_VERSION = "2022-11-28"
    }

    private fun open(url: String, method: String, accept: String = "application/vnd.github+json"): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = 20000
        conn.readTimeout = 30000
        conn.setRequestProperty("Accept", accept)
        conn.setRequestProperty("X-GitHub-Api-Version", API_VERSION)
        conn.setRequestProperty("User-Agent", "Monolith-Android/1.0")
        tokenProvider()?.takeIf { it.isNotBlank() }?.let {
            conn.setRequestProperty("Authorization", "Bearer $it")
        }
        return conn
    }

    private fun readStream(conn: HttpURLConnection): Pair<Int, String> {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = if (stream != null) {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } else {
            ""
        }
        return code to text
    }

    private fun extractError(code: Int, body: String): String {
        return try {
            val msg = JSONObject(body).optString("message", "")
            if (msg.isNotBlank()) "HTTP $code: $msg" else "HTTP $code"
        } catch (_: Exception) {
            "HTTP $code"
        }
    }

    fun getUser(overrideToken: String? = null): ApiResult<GitHubUser> {
        return try {
            val conn = (URL("$BASE/user").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15000
                readTimeout = 20000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("X-GitHub-Api-Version", API_VERSION)
                setRequestProperty("User-Agent", "Monolith-Android/1.0")
                val tk = overrideToken ?: tokenProvider()
                if (!tk.isNullOrBlank()) setRequestProperty("Authorization", "Bearer $tk")
            }
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) return ApiResult(false, error = extractError(code, body), httpCode = code)
            val o = JSONObject(body)
            ApiResult(
                true,
                GitHubUser(
                    login = o.optString("login"),
                    name = o.optString("name", o.optString("login")),
                    publicRepos = o.optInt("public_repos", 0),
                    privateRepos = o.optInt("total_private_repos", o.optInt("owned_private_repos", 0))
                ),
                httpCode = code
            )
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Bağlantı hatası")
        }
    }

    fun listRepos(): ApiResult<List<RepoInfo>> {
        return try {
            val conn = open("$BASE/user/repos?sort=updated&per_page=100&affiliation=owner,collaborator", "GET")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) return ApiResult(false, error = extractError(code, body), httpCode = code)
            val arr = JSONArray(body)
            val list = (0 until arr.length()).map { i -> parseRepo(arr.getJSONObject(i)) }
            ApiResult(true, list, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Repo listesi alınamadı")
        }
    }

    fun createRepo(name: String, description: String, isPrivate: Boolean, autoInit: Boolean = true): ApiResult<RepoInfo> {
        return try {
            val conn = open("$BASE/user/repos", "POST")
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            val payload = JSONObject().apply {
                put("name", name.trim())
                put("description", description.trim())
                put("private", isPrivate)
                put("auto_init", autoInit)
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) return ApiResult(false, error = extractError(code, body), httpCode = code)
            ApiResult(true, parseRepo(JSONObject(body)), httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Repo oluşturulamadı")
        }
    }

    fun deleteRepo(fullName: String): ApiResult<Unit> {
        return try {
            val conn = open("$BASE/repos/$fullName", "DELETE")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299 && code != 204) {
                return ApiResult(false, error = extractError(code, body), httpCode = code)
            }
            ApiResult(true, Unit, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Repo silinemedi")
        }
    }

    private fun getFileSha(fullName: String, path: String, branch: String): String? {
        return try {
            val encodedPath = path.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val conn = open("$BASE/repos/$fullName/contents/$encodedPath?ref=$branch", "GET")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code == 200) JSONObject(body).optString("sha", null) else null
        } catch (_: Exception) {
            null
        }
    }

    fun putFile(
        fullName: String,
        path: String,
        contentBytes: ByteArray,
        commitMessage: String,
        branch: String = "main"
    ): ApiResult<Unit> {
        return try {
            val cleanPath = path.trimStart('/')
            val existingSha = getFileSha(fullName, cleanPath, branch)
            val encodedPath = cleanPath.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val conn = open("$BASE/repos/$fullName/contents/$encodedPath", "PUT")
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")

            val payload = JSONObject().apply {
                put("message", commitMessage.ifBlank { "Monolith: $cleanPath güncellendi" })
                put("content", Base64.encodeToString(contentBytes, Base64.NO_WRAP))
                put("branch", branch)
                if (!existingSha.isNullOrBlank()) {
                    put("sha", existingSha)
                }
            }
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) return ApiResult(false, error = extractError(code, body), httpCode = code)
            ApiResult(true, Unit, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Dosya yüklenemedi: $path")
        }
    }

    fun listWorkflowRuns(fullName: String): ApiResult<List<WorkflowRun>> {
        return try {
            val conn = open("$BASE/repos/$fullName/actions/runs?per_page=10", "GET")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) return ApiResult(false, error = extractError(code, body), httpCode = code)
            val runs = JSONObject(body).optJSONArray("workflow_runs") ?: JSONArray()
            val list = (0 until runs.length()).map { i ->
                val o = runs.getJSONObject(i)
                WorkflowRun(
                    id = o.optLong("id"),
                    name = o.optString("name", "Workflow"),
                    status = o.optString("status", ""),
                    conclusion = if (o.isNull("conclusion")) "" else o.optString("conclusion", ""),
                    htmlUrl = o.optString("html_url", ""),
                    createdAt = o.optString("created_at", ""),
                    runNumber = o.optInt("run_number", 0)
                )
            }
            ApiResult(true, list, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Workflow durumu alınamadı")
        }
    }

    fun listReleases(fullName: String): ApiResult<List<ReleaseInfo>> {
        return try {
            val conn = open("$BASE/repos/$fullName/releases?per_page=15", "GET")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) return ApiResult(false, error = extractError(code, body), httpCode = code)
            val arr = JSONArray(body)
            val list = (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val assetsArr = o.optJSONArray("assets") ?: JSONArray()
                val assets = (0 until assetsArr.length()).map { j ->
                    val a = assetsArr.getJSONObject(j)
                    ApkAsset(
                        id = a.optLong("id"),
                        name = a.optString("name"),
                        sizeBytes = a.optLong("size", 0L),
                        downloadUrl = a.optString("browser_download_url"),
                        apiAssetUrl = a.optString("url")
                    )
                }
                ReleaseInfo(
                    id = o.optLong("id"),
                    tagName = o.optString("tag_name", "v0.0.0"),
                    name = o.optString("name").ifBlank { o.optString("tag_name", "Release") },
                    body = o.optString("body", ""),
                    publishedAt = o.optString("published_at", ""),
                    htmlUrl = o.optString("html_url", ""),
                    isPrerelease = o.optBoolean("prerelease", false),
                    assets = assets
                )
            }
            ApiResult(true, list, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Release listesi alınamadı")
        }
    }

    /**
     * Gizli ve açık repolardan APK indirir.
     * GitHub Private repo asset yönlendirmesinde (302 -> S3 signed URL) Authorization başlığını düşürerek indirir.
     */
    fun downloadApkAsset(
        asset: ApkAsset,
        destFile: File,
        onProgress: (Int) -> Unit
    ): ApiResult<File> {
        return try {
            var currentUrl = asset.apiAssetUrl.ifBlank { asset.downloadUrl }
            var sendAuth = true
            var conn: HttpURLConnection? = null
            var redirects = 0

            while (redirects < 6) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 20000
                    readTimeout = 60000
                    setRequestProperty("Accept", "application/octet-stream")
                    setRequestProperty("User-Agent", "Monolith-Android/1.0")
                    if (sendAuth) {
                        tokenProvider()?.takeIf { it.isNotBlank() }?.let {
                            setRequestProperty("Authorization", "Bearer $it")
                        }
                    }
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val location = conn.getHeaderField("Location") ?: break
                    conn.disconnect()
                    currentUrl = location
                    // S3 / CDN yönlendirmesinde Authorization başlığı hata verir
                    sendAuth = currentUrl.contains("api.github.com")
                    redirects++
                } else {
                    break
                }
            }

            if (conn == null) return ApiResult(false, error = "İndirme bağlantısı açılamadı")
            val code = conn.responseCode
            if (code !in 200..299) {
                val err = readStream(conn).second
                conn.disconnect()
                return ApiResult(false, error = extractError(code, err), httpCode = code)
            }

            val total = if (conn.contentLengthLong > 0) conn.contentLengthLong else asset.sizeBytes
            destFile.parentFile?.mkdirs()
            conn.inputStream.use { input ->
                FileOutputStream(destFile).use { output ->
                    val buf = ByteArray(16 * 1024)
                    var downloaded = 0L
                    var read: Int
                    while (input.read(buf).also { read = it } != -1) {
                        output.write(buf, 0, read)
                        downloaded += read
                        if (total > 0) {
                            onProgress(((downloaded * 100) / total).toInt().coerceIn(0, 100))
                        }
                    }
                }
            }
            conn.disconnect()
            onProgress(100)
            ApiResult(true, destFile, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "APK indirilemedi")
        }
    }


    /**
     * Başarısız GitHub Actions çalışmasının adım özetini ve ham hata kaydını (log) çeker.
     * Zip log indirmesi S3/Azure 302 yönlendirmesinde Authorization başlığını düşürerek çalışır.
     */
    fun fetchFailedRunLog(fullName: String, runId: Long): ApiResult<String> {
        val sb = StringBuilder()
        var failedJobIds = mutableListOf<Pair<Long, String>>()
        try {
            val conn = open("$BASE/repos/$fullName/actions/runs/$runId/jobs?per_page=30", "GET")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code in 200..299) {
                val jobsArr = JSONObject(body).optJSONArray("jobs") ?: JSONArray()
                for (i in 0 until jobsArr.length()) {
                    val j = jobsArr.getJSONObject(i)
                    val jName = j.optString("name", "job")
                    val jConc = if (j.isNull("conclusion")) "" else j.optString("conclusion", "")
                    if (jConc == "failure" || jConc == "cancelled" || jConc == "timed_out") {
                        failedJobIds.add(j.optLong("id") to jName)
                        sb.append("Hatalı iş: ").append(jName).append(" (").append(jConc).append(")\n")
                        val steps = j.optJSONArray("steps") ?: JSONArray()
                        for (k in 0 until steps.length()) {
                            val s = steps.getJSONObject(k)
                            val sConc = if (s.isNull("conclusion")) "" else s.optString("conclusion", "")
                            if (sConc == "failure" || sConc == "cancelled" || sConc == "timed_out") {
                                sb.append("  - Adım: ").append(s.optString("name", "?")).append(" [").append(sConc).append("]\n")
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            sb.append("Adım özeti alınamadı: ").append(e.message ?: "bilinmeyen hata").append("\n")
        }

        // Çalışma log zip'ini indir ve en önemli hata satırlarını ayıkla
        try {
            var currentUrl = "$BASE/repos/$fullName/actions/runs/$runId/logs"
            var sendAuth = true
            var conn: HttpURLConnection? = null
            var redirects = 0
            while (redirects < 6) {
                conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                    connectTimeout = 20000
                    readTimeout = 45000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "Monolith-Android/1.0")
                    if (sendAuth) {
                        tokenProvider()?.takeIf { it.isNotBlank() }?.let {
                            setRequestProperty("Authorization", "Bearer $it")
                        }
                    }
                }
                val code = conn.responseCode
                if (code in listOf(301, 302, 303, 307, 308)) {
                    val loc = conn.getHeaderField("Location") ?: break
                    conn.disconnect()
                    currentUrl = loc
                    sendAuth = currentUrl.contains("api.github.com")
                    redirects++
                } else {
                    break
                }
            }

            if (conn != null && conn.responseCode in 200..299) {
                val maxZipBytes = 6 * 1024 * 1024
                val logEntries = mutableListOf<Pair<String, String>>()
                conn.inputStream.use { rawIn ->
                    ZipInputStream(rawIn).use { zis ->
                        val buf = ByteArray(8192)
                        var totalRead = 0
                        while (true) {
                            val entry = zis.nextEntry ?: break
                            if (!entry.isDirectory && entry.name.endsWith(".txt", true)) {
                                val out = ByteArrayOutputStream()
                                var r: Int
                                while (zis.read(buf).also { r = it } != -1 && totalRead < maxZipBytes) {
                                    out.write(buf, 0, r)
                                    totalRead += r
                                }
                                val text = out.toString("UTF-8")
                                if (text.isNotBlank()) {
                                    logEntries.add(entry.name to text)
                                }
                            }
                            zis.closeEntry()
                            if (totalRead >= maxZipBytes) break
                        }
                    }
                }
                conn.disconnect()

                val errorKeywords = listOf(
                    "##[error]", "error:", "e: file://", "exception", "failure:",
                    "failed", "cannot find symbol", "unresolved reference", "build failed",
                    "execution failed", "permission denied", "not found", "command failed",
                    "syntax error", "timeout", "outofmemoryerror", "compilation error"
                )
                val extracted = mutableListOf<String>()
                for ((name, content) in logEntries) {
                    val lines = content.lines()
                    val matchedIdx = mutableListOf<Int>()
                    lines.forEachIndexed { idx, line ->
                        val lower = line.lowercase()
                        if (errorKeywords.any { lower.contains(it) }) {
                            matchedIdx.add(idx)
                        }
                    }
                    if (matchedIdx.isNotEmpty()) {
                        extracted.add("--- $name ---")
                        val kept = linkedSetOf<Int>()
                        matchedIdx.takeLast(35).forEach { i ->
                            val start = (i - 1).coerceAtLeast(0)
                            val end = (i + 2).coerceAtMost(lines.lastIndex)
                            for (k in start..end) kept.add(k)
                        }
                        kept.sorted().forEach { idx ->
                            val clean = lines[idx].replace(Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d+Z\\s?"), "")
                            extracted.add(clean)
                        }
                    }
                }

                if (extracted.isNotEmpty()) {
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append(extracted.takeLast(160).joinToString("\n"))
                } else if (logEntries.isNotEmpty()) {
                    val lastEntry = logEntries.last()
                    if (sb.isNotEmpty()) sb.append("\n")
                    sb.append("--- ").append(lastEntry.first).append(" (son satırlar) ---\n")
                    lastEntry.second.lines().takeLast(100).forEach { line ->
                        val clean = line.replace(Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d+Z\\s?"), "")
                        sb.append(clean).append("\n")
                    }
                }
            } else {
                conn?.disconnect()
            }
        } catch (e: Exception) {
            if (sb.isNotEmpty()) sb.append("\n")
            sb.append("Detaylı log indirilemedi: ").append(e.message ?: "bilinmeyen hata")
        }

        val finalText = sb.toString().trim().take(12000)
        return if (finalText.isNotBlank()) {
            ApiResult(true, finalText)
        } else {
            ApiResult(false, error = "Hata kaydı alınamadı.")
        }
    }


    /**
     * Bir GitHub deposunun klasör ve dosya içeriğini listeler.
     */
    fun listRepoContents(fullName: String, path: String = ""): ApiResult<List<RepoContentItem>> {
        return try {
            val clean = path.trim('/').split("/").filter { it.isNotBlank() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val url = if (clean.isBlank()) {
                "$BASE/repos/$fullName/contents"
            } else {
                "$BASE/repos/$fullName/contents/$clean"
            }
            val conn = open(url, "GET")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) {
                return ApiResult(false, error = extractError(code, body), httpCode = code)
            }
            val trimmed = body.trim()
            val list = mutableListOf<RepoContentItem>()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    list.add(
                        RepoContentItem(
                            name = o.optString("name", ""),
                            path = o.optString("path", ""),
                            type = o.optString("type", "file"),
                            size = o.optLong("size", 0L),
                            downloadUrl = if (o.isNull("download_url")) "" else o.optString("download_url", ""),
                            htmlUrl = o.optString("html_url", "")
                        )
                    )
                }
            } else if (trimmed.startsWith("{")) {
                val o = JSONObject(trimmed)
                list.add(
                    RepoContentItem(
                        name = o.optString("name", ""),
                        path = o.optString("path", ""),
                        type = o.optString("type", "file"),
                        size = o.optLong("size", 0L),
                        downloadUrl = if (o.isNull("download_url")) "" else o.optString("download_url", ""),
                        htmlUrl = o.optString("html_url", "")
                    )
                )
            }
            val sorted = list.sortedWith(
                compareBy<RepoContentItem> { it.type != "dir" }.thenBy { it.name.lowercase() }
            )
            ApiResult(true, sorted, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Depo içeriği alınamadı")
        }
    }

    /**
     * Depo içindeki bir metin/kod dosyasının içeriğini UTF-8 olarak okur.
     */
    fun readRepoFileText(fullName: String, path: String): ApiResult<String> {
        return try {
            val clean = path.trim('/').split("/").filter { it.isNotBlank() }
                .joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }
            val conn = open("$BASE/repos/$fullName/contents/$clean", "GET")
            val (code, body) = readStream(conn)
            conn.disconnect()
            if (code !in 200..299) {
                return ApiResult(false, error = extractError(code, body), httpCode = code)
            }
            val o = JSONObject(body)
            val size = o.optLong("size", 0L)
            if (size > 250_000L) {
                return ApiResult(false, error = "Dosya önizleme için çok büyük (${size / 1024} KB). GitHub'da açabilirsin.")
            }
            val encoding = o.optString("encoding", "")
            val raw = o.optString("content", "")
            if (encoding == "base64" && raw.isNotBlank()) {
                val decoded = Base64.decode(raw.replace("\n", "").replace("\r", ""), Base64.DEFAULT)
                ApiResult(true, String(decoded, Charsets.UTF_8), httpCode = code)
            } else {
                ApiResult(false, error = "Bu dosya ikili (binary) formatta olabilir; metin önizlemesi yok.")
            }
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Dosya okunamadı")
        }
    }


    /**
     * Depoya GitHub Actions Secret ekler veya günceller.
     * Reponun public key'i ile Lazysodium (crypto_box_seal) şifrelemesi yapar.
     */
    fun setRepoSecret(fullName: String, secretName: String, secretValue: String): ApiResult<Unit> {
        return try {
            val cleanName = secretName.trim().uppercase()
            if (cleanName.isBlank()) return ApiResult(false, error = "Secret adı boş olamaz.")

            val pkConn = open("$BASE/repos/$fullName/actions/secrets/public-key", "GET")
            val (pkCode, pkBody) = readStream(pkConn)
            pkConn.disconnect()
            if (pkCode !in 200..299) {
                return ApiResult(false, error = extractError(pkCode, pkBody), httpCode = pkCode)
            }
            val pkJson = JSONObject(pkBody)
            val keyId = pkJson.optString("key_id", "")
            val pubKeyB64 = pkJson.optString("key", "")
            if (keyId.isBlank() || pubKeyB64.isBlank()) {
                return ApiResult(false, error = "Reponun açık anahtarı alınamadı.")
            }

            val lazySodium = com.goterl.lazysodium.LazySodiumAndroid(com.goterl.lazysodium.SodiumAndroid())
            val pubKeyBytes = Base64.decode(pubKeyB64, Base64.NO_WRAP)
            val msgBytes = secretValue.toByteArray(Charsets.UTF_8)
            val cipherBytes = ByteArray(msgBytes.size + com.goterl.lazysodium.interfaces.Box.SEALBYTES)
            val sealed = lazySodium.cryptoBoxSeal(cipherBytes, msgBytes, msgBytes.size.toLong(), pubKeyBytes)
            if (!sealed) {
                return ApiResult(false, error = "Secret LibSodium ile şifrelenemedi.")
            }
            val encryptedB64 = Base64.encodeToString(cipherBytes, Base64.NO_WRAP)

            val encodedName = URLEncoder.encode(cleanName, "UTF-8")
            val putConn = open("$BASE/repos/$fullName/actions/secrets/$encodedName", "PUT")
            putConn.doOutput = true
            putConn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            val payload = JSONObject().apply {
                put("encrypted_value", encryptedB64)
                put("key_id", keyId)
            }
            putConn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
            val (code, body) = readStream(putConn)
            putConn.disconnect()
            if (code !in 200..299) {
                return ApiResult(false, error = extractError(code, body), httpCode = code)
            }
            ApiResult(true, Unit, httpCode = code)
        } catch (e: Exception) {
            ApiResult(false, error = e.message ?: "Secret kaydedilemedi")
        }
    }

    private fun parseRepo(o: JSONObject): RepoInfo {
        val ownerObj = o.optJSONObject("owner")
        return RepoInfo(
            name = o.optString("name"),
            fullName = o.optString("full_name"),
            owner = ownerObj?.optString("login") ?: o.optString("full_name").substringBefore("/"),
            description = if (o.isNull("description")) "" else o.optString("description", ""),
            isPrivate = o.optBoolean("private", false),
            defaultBranch = o.optString("default_branch", "main"),
            htmlUrl = o.optString("html_url", ""),
            updatedAt = o.optString("updated_at", "")
        )
    }
}
