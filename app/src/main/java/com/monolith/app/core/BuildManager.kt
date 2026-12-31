package com.monolith.app.core

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.monolith.app.model.UploadFileItem
import com.monolith.app.util.ApkFileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Kalıcı paralel APK derleme yöneticisi.
 * Uygulamayı tamamen kapatıp tekrar açsan bile tüm işler SharedPreferences'tan
 * yüklenir ve devam eden GitHub Actions derlemeleri otomatik kaldığı yerden takip edilir.
 */
object BuildManager {

    private const val PREF_NAME = "monolith_jobs"
    private const val KEY_JOBS = "jobs_json"

    enum class JobState { RUNNING, READY, FAILED }

    data class BuildJob(
        val id: String,
        val title: String,
        val repoName: String,
        var fullName: String = "",
        val deleteAfterDone: Boolean,
        var state: JobState = JobState.RUNNING,
        var stageText: String = "Başlatılıyor...",
        var progress: Float = 0.08f,
        var apkFile: File? = null,
        var errorLog: String = "",
        var runUrl: String = "",
        val logs: MutableList<String> = mutableListOf(),
        val createdAtSec: Long = System.currentTimeMillis() / 1000
    )

    private val executor = Executors.newCachedThreadPool()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val jobs = CopyOnWriteArrayList<BuildJob>()
    private val activePolls = mutableSetOf<String>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Volatile
    private var initialized = false
    private var appContextRef: Context? = null

    fun init(context: Context, api: GitHubApi, tokenStore: TokenStore) {
        appContextRef = context.applicationContext
        if (initialized) return
        initialized = true
        loadFromDisk(context.applicationContext)

        // Uygulama yeniden açıldığında hâlâ çalışan işleri otomatik kaldığı yerden takip et
        jobs.filter { it.state == JobState.RUNNING && it.fullName.contains("/") }.forEach { job ->
            resumePolling(context.applicationContext, tokenStore, api, job)
        }
    }

    fun addListener(listener: () -> Unit) {
        if (!listeners.contains(listener)) listeners.add(listener)
    }

    fun removeListener(listener: () -> Unit) {
        listeners.remove(listener)
    }

    fun getJobs(): List<BuildJob> = jobs.toList()

    fun getRunningCount(): Int = jobs.count { it.state == JobState.RUNNING }

    fun getReadyCount(): Int = jobs.count { it.state == JobState.READY }

    fun deleteJob(jobId: String) {
        val target = jobs.find { it.id == jobId }
        target?.apkFile?.let { f ->
            try {
                if (f.exists()) f.delete()
            } catch (_: Exception) {
            }
        }
        jobs.removeAll { it.id == jobId }
        saveToDisk()
        notifyListeners()
    }

    fun saveJobApk(context: Context, jobId: String): String? {
        val target = jobs.find { it.id == jobId } ?: return null
        val file = target.apkFile ?: return null
        if (!file.exists()) return null
        val saved = ApkFileProvider.saveToDownloadsMonolith(context.applicationContext, file, file.name)
        if (saved != null) {
            log(target, "[OK] Kaydedildi: $saved")
        }
        return saved
    }

    fun clearFinished() {
        jobs.removeAll { it.state != JobState.RUNNING }
        saveToDisk()
        notifyListeners()
    }

    fun showErrorLogDialog(context: Context, job: BuildJob) {
        val logText = buildString {
            append("Proje: ").append(job.title).append("\n")
            if (job.fullName.isNotBlank()) append("Depo: ").append(job.fullName).append("\n")
            if (job.stageText.isNotBlank()) append("Durum: ").append(job.stageText).append("\n")
            if (job.runUrl.isNotBlank()) append("Actions: ").append(job.runUrl).append("\n")
            append("\n")
            if (job.errorLog.isNotBlank()) {
                append(job.errorLog)
            } else {
                synchronized(job.logs) {
                    if (job.logs.isNotEmpty()) append(job.logs.joinToString("\n"))
                    else append("Kayıtlı hata detayı bulunamadı.")
                }
            }
        }.trim()

        val dialog = android.app.Dialog(context)
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)
        val root = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            background = com.monolith.app.ui.MonoDesign.rounded(context, com.monolith.app.ui.MonoDesign.SURFACE, radiusDp = 16, strokeColor = com.monolith.app.ui.MonoDesign.INK_PRIMARY, strokeDp = 2)
            val p = com.monolith.app.ui.MonoDesign.dp(context, 16)
            setPadding(p, p, p, p)
        }

        val header = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = android.view.Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, com.monolith.app.ui.MonoDesign.dp(context, 8))
            addView(android.widget.TextView(context).apply {
                text = "Hata Kaydı"
                typeface = com.monolith.app.ui.MonoDesign.displayTypeface(true)
                textSize = 15.5f
                setTextColor(com.monolith.app.ui.MonoDesign.INK_PRIMARY)
                layoutParams = android.widget.LinearLayout.LayoutParams(0, android.widget.LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(android.widget.TextView(context).apply {
                text = "Kapat"
                typeface = com.monolith.app.ui.MonoDesign.sansTypeface(false)
                textSize = 12.5f
                setTextColor(com.monolith.app.ui.MonoDesign.TEXT_MUTED)
                setOnClickListener { dialog.dismiss() }
            })
        }
        root.addView(header)

        val scroll = android.widget.ScrollView(context).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(
                android.widget.LinearLayout.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.45f).toInt()
            ).apply { bottomMargin = com.monolith.app.ui.MonoDesign.dp(context, 10) }
            background = com.monolith.app.ui.MonoDesign.rounded(
                context,
                com.monolith.app.ui.MonoDesign.INK_PRIMARY,
                radiusDp = 10,
                strokeColor = com.monolith.app.ui.MonoDesign.BORDER,
                strokeDp = 1
            )
            val sp = com.monolith.app.ui.MonoDesign.dp(context, 10)
            setPadding(sp, sp, sp, sp)
            addView(android.widget.TextView(context).apply {
                text = logText
                typeface = com.monolith.app.ui.MonoDesign.monoTypeface(false)
                textSize = 10.5f
                setTextColor(com.monolith.app.ui.MonoDesign.SURFACE)
                setTextIsSelectable(true)
            })
        }
        root.addView(scroll)

        val btnRow = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            addView(com.monolith.app.ui.MonoDesign.primaryButton(context, "Kopyala", 38).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(0, com.monolith.app.ui.MonoDesign.dp(context, 38), 1f).apply {
                    rightMargin = com.monolith.app.ui.MonoDesign.dp(context, 6)
                }
                setOnClickListener {
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    cm.setPrimaryClip(android.content.ClipData.newPlainText("Monolith Hata Kaydı", logText))
                    Toast.makeText(context, "Hata kaydı panoya kopyalandı.", Toast.LENGTH_SHORT).show()
                }
            })
            addView(com.monolith.app.ui.MonoDesign.secondaryButton(context, "Paylaş", 38).apply {
                layoutParams = android.widget.LinearLayout.LayoutParams(0, com.monolith.app.ui.MonoDesign.dp(context, 38), 1f).apply {
                    if (job.runUrl.isNotBlank()) rightMargin = com.monolith.app.ui.MonoDesign.dp(context, 6)
                }
                setOnClickListener {
                    val shareIntent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(android.content.Intent.EXTRA_SUBJECT, "Monolith Derleme Hatası: ${job.title}")
                        putExtra(android.content.Intent.EXTRA_TEXT, logText)
                    }
                    context.startActivity(android.content.Intent.createChooser(shareIntent, "Hata kaydını paylaş"))
                }
            })
            if (job.runUrl.isNotBlank()) {
                addView(com.monolith.app.ui.MonoDesign.secondaryButton(context, "GitHub", 38).apply {
                    layoutParams = android.widget.LinearLayout.LayoutParams(0, com.monolith.app.ui.MonoDesign.dp(context, 38), 0.9f)
                    setOnClickListener {
                        try {
                            context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(job.runUrl)))
                        } catch (_: Exception) {
                        }
                    }
                })
            }
        }
        root.addView(btnRow)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.92).toInt(),
                android.widget.LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
    }

    private fun notifyListeners() {
        mainHandler.post {
            listeners.forEach { it.invoke() }
        }
    }

    private fun log(job: BuildJob, msg: String, stage: String? = null, progress: Float? = null) {
        synchronized(job.logs) {
            job.logs.add(msg)
            if (job.logs.size > 30) job.logs.removeAt(0)
        }
        if (stage != null) job.stageText = stage
        if (progress != null) job.progress = progress.coerceIn(0f, 1f)
        saveToDisk()
        notifyListeners()
    }

    private fun saveToDisk() {
        val ctx = appContextRef ?: return
        try {
            val arr = JSONArray()
            jobs.forEach { j ->
                val o = JSONObject().apply {
                    put("id", j.id)
                    put("title", j.title)
                    put("repoName", j.repoName)
                    put("fullName", j.fullName)
                    put("deleteAfterDone", j.deleteAfterDone)
                    put("state", j.state.name)
                    put("stageText", j.stageText)
                    put("progress", j.progress.toDouble())
                    put("apkPath", j.apkFile?.absolutePath ?: "")
                    put("errorLog", j.errorLog.take(12000))
                    put("runUrl", j.runUrl)
                    put("createdAtSec", j.createdAtSec)
                    val lArr = JSONArray()
                    synchronized(j.logs) { j.logs.takeLast(12).forEach { lArr.put(it) } }
                    put("logs", lArr)
                }
                arr.put(o)
            }
            ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_JOBS, arr.toString())
                .apply()
        } catch (_: Exception) {
        }
    }

    private fun loadFromDisk(ctx: Context) {
        try {
            val raw = ctx.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
                .getString(KEY_JOBS, "[]") ?: "[]"
            val arr = JSONArray(raw)
            jobs.clear()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val apkPath = o.optString("apkPath", "")
                val apkFile = if (apkPath.isNotBlank()) File(apkPath).takeIf { it.exists() } else null
                val stateRaw = o.optString("state", JobState.FAILED.name)
                val parsedState = try {
                    JobState.valueOf(stateRaw)
                } catch (_: Exception) {
                    JobState.FAILED
                }
                val logs = mutableListOf<String>()
                val lArr = o.optJSONArray("logs") ?: JSONArray()
                for (k in 0 until lArr.length()) logs.add(lArr.getString(k))

                val finalState = if (parsedState == JobState.READY && apkFile == null) {
                    JobState.FAILED
                } else if (parsedState == JobState.RUNNING && o.optString("fullName", "").isBlank()) {
                    JobState.FAILED
                } else {
                    parsedState
                }

                jobs.add(
                    BuildJob(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        title = o.optString("title", "APK Derlemesi"),
                        repoName = o.optString("repoName", ""),
                        fullName = o.optString("fullName", ""),
                        deleteAfterDone = o.optBoolean("deleteAfterDone", true),
                        state = finalState,
                        stageText = o.optString("stageText", ""),
                        progress = o.optDouble("progress", 0.0).toFloat(),
                        apkFile = apkFile,
                        errorLog = o.optString("errorLog", ""),
                        runUrl = o.optString("runUrl", ""),
                        logs = logs,
                        createdAtSec = o.optLong("createdAtSec", System.currentTimeMillis() / 1000)
                    )
                )
            }
        } catch (_: Exception) {
        }
    }

    fun enqueueBuild(
        context: Context,
        tokenStore: TokenStore,
        api: GitHubApi,
        pickedItems: List<Pair<Uri, String>>,
        deleteAfterDone: Boolean
    ): BuildJob {
        val appContext = context.applicationContext
        appContextRef = appContext
        val firstLabel = pickedItems.firstOrNull()?.second?.take(28) ?: "APK Derlemesi"
        val stamp = System.currentTimeMillis() / 1000
        val tempRepoName = "monolith-tmp-$stamp-${(100..999).random()}"

        val uploadItems = pickedItems.mapNotNull { (uri, name) ->
            val bytes = try {
                appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            } catch (_: Exception) {
                null
            } ?: return@mapNotNull null
            val targetPath = if (name.endsWith(".yml", true) || name.endsWith(".yaml", true)) {
                ".github/workflows/$name"
            } else {
                name
            }
            UploadFileItem(uri = null, displayName = name, targetPath = targetPath, bytes = bytes)
        }

        val job = BuildJob(
            id = UUID.randomUUID().toString(),
            title = if (pickedItems.size == 1) firstLabel else "$firstLabel (+${pickedItems.size - 1})",
            repoName = tempRepoName,
            deleteAfterDone = deleteAfterDone,
            createdAtSec = stamp
        )
        jobs.add(0, job)
        saveToDisk()
        notifyListeners()

        executor.execute {
            try {
                if (uploadItems.isEmpty()) {
                    job.state = JobState.FAILED
                    log(job, "Seçilen dosyalar okunamadı.", "Dosya okunamadı", 0f)
                    return@execute
                }

                log(job, "Gizli depo açılıyor: $tempRepoName", "Depo açılıyor...", 0.14f)
                val repoRes = api.createRepo(
                    name = tempRepoName,
                    description = "Monolith paralel derleme deposu",
                    isPrivate = true,
                    autoInit = true
                )
                if (!repoRes.ok || repoRes.data == null) {
                    job.state = JobState.FAILED
                    log(job, "Hata: ${repoRes.error}", "Depo açılamadı", 0f)
                    return@execute
                }

                val repo = repoRes.data
                job.fullName = repo.fullName
                val branch = repo.defaultBranch.ifBlank { "main" }
                log(job, "[OK] Depo hazır: ${repo.fullName}", "Dosyalar yükleniyor...", 0.25f)
                Thread.sleep(900)

                val hasYml = uploadItems.any {
                    it.targetPath.endsWith(".yml", true) || it.targetPath.endsWith(".yaml", true)
                }
                val queue = uploadItems.toMutableList()
                if (!hasYml) {
                    val autoYml = YmlGenerator.generate(
                        template = YmlGenerator.Template.ANDROID_DEBUG,
                        workflowName = "Monolith Quick APK",
                        branch = branch,
                        javaVersion = "17",
                        tagPrefix = "v1.0",
                        releaseTitle = "Quick Build",
                        releaseBody = "Monolith ile otomatik derlendi.",
                        apkGlob = "_monolith_out/*.apk"
                    )
                    queue.add(
                        UploadFileItem(
                            uri = null,
                            displayName = "monolith-quick.yml",
                            targetPath = ".github/workflows/monolith-quick.yml",
                            bytes = autoYml.toByteArray(Charsets.UTF_8)
                        )
                    )
                }

                queue.forEachIndexed { idx, item ->
                    val data = item.bytes ?: return@forEachIndexed
                    val up = api.putFile(repo.fullName, item.targetPath, data, "Monolith build", branch)
                    if (up.ok) {
                        log(job, "[OK] Yüklendi (${idx + 1}/${queue.size}): ${item.targetPath}")
                    } else {
                        log(job, "Hata (${item.targetPath}): ${up.error}")
                    }
                }
                log(job, "GitHub Actions başladı...", "Derleniyor...", 0.44f)
                pollAndFinalize(appContext, tokenStore, api, job)
            } catch (e: Exception) {
                job.state = JobState.FAILED
                log(job, "Hata: ${e.message}", "Hata oluştu", 0f)
            }
        }

        return job
    }

    private fun resumePolling(
        appContext: Context,
        tokenStore: TokenStore,
        api: GitHubApi,
        job: BuildJob
    ) {
        synchronized(activePolls) {
            if (!activePolls.add(job.id)) return
        }
        executor.execute {
            try {
                log(job, "Uygulama açıldı, derleme kaldığı yerden takip ediliyor...", "Takip devam ediyor...", job.progress.coerceAtLeast(0.45f))
                pollAndFinalize(appContext, tokenStore, api, job)
            } finally {
                synchronized(activePolls) { activePolls.remove(job.id) }
            }
        }
    }

    private fun pollAndFinalize(
        appContext: Context,
        tokenStore: TokenStore,
        api: GitHubApi,
        job: BuildJob
    ) {
        val fullName = job.fullName
        if (fullName.isBlank()) return

        var apkFound = false
        for (attempt in 1..60) {
            Thread.sleep(5000)
            val runsRes = api.listWorkflowRuns(fullName)
            val latestRun = runsRes.data?.firstOrNull()
            if (latestRun != null) {
                val frac = (0.46f + attempt * 0.008f).coerceAtMost(0.84f)
                if (latestRun.status != "completed") {
                    job.stageText = "Derleniyor (#${latestRun.runNumber})..."
                    job.progress = frac
                    saveToDisk()
                    notifyListeners()
                } else if (latestRun.conclusion == "failure" || latestRun.conclusion == "cancelled" || latestRun.conclusion == "timed_out") {
                    job.state = JobState.FAILED
                    job.runUrl = latestRun.htmlUrl
                    log(job, "Hata kaydı çekiliyor...", "Hata kaydı alınıyor...", frac)
                    val logRes = api.fetchFailedRunLog(fullName, latestRun.id)
                    job.errorLog = if (logRes.ok && !logRes.data.isNullOrBlank()) {
                        logRes.data
                    } else {
                        "İş: ${latestRun.name} (#${latestRun.runNumber})\nDurum: ${latestRun.conclusion}\nLink: ${latestRun.htmlUrl}\nNot: ${logRes.error ?: "Detaylı log indirilemedi."}"
                    }
                    log(job, "Hata: Actions çalışması başarısız. 'Hata Kaydı' butonundan görüntüle/paylaş.", "Derleme başarısız", frac)
                    mainHandler.post {
                        Toast.makeText(
                            appContext,
                            "Derleme başarısız: ${job.title} — Hata kaydı hazır.",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                    break
                }
            }

            val relRes = api.listReleases(fullName)
            val apk = relRes.data?.firstOrNull()?.apkAssets?.firstOrNull()
            if (apk != null) {
                apkFound = true
                log(job, "[OK] APK bulundu: ${apk.name}", "İndiriliyor...", 0.88f)
                val safeName = "${job.createdAtSec}_${apk.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")}"
                val dest = File(ApkFileProvider.getApkCacheDir(appContext), safeName)
                val dl = api.downloadApkAsset(apk, dest) { pct ->
                    job.stageText = "İndiriliyor %$pct"
                    job.progress = 0.88f + (pct / 100f) * 0.12f
                    notifyListeners()
                }
                if (dl.ok && dl.data != null) {
                    job.apkFile = dl.data
                    job.state = JobState.READY
                    if (tokenStore.isSaveToStorage()) {
                        val savedPath = ApkFileProvider.saveToDownloadsMonolith(appContext, dl.data, safeName)
                        if (savedPath != null) {
                            log(job, "[OK] Kaydedildi: $savedPath")
                        }
                    }
                    log(job, "[OK] APK hazır: ${dl.data.name}", "Yüklemeye hazır", 1f)
                    if (tokenStore.isAutoInstall()) {
                        mainHandler.post {
                            try {
                                appContext.startActivity(ApkFileProvider.buildInstallIntent(appContext, dl.data))
                            } catch (_: Exception) {
                            }
                        }
                    }
                } else {
                    job.state = JobState.FAILED
                    log(job, "İndirme hatası: ${dl.error}", "İndirilemedi", 0.88f)
                }
                break
            }
        }

        if (!apkFound && job.state == JobState.RUNNING) {
            job.state = JobState.FAILED
            val lastRun = api.listWorkflowRuns(fullName).data?.firstOrNull()
            if (lastRun != null) {
                job.runUrl = lastRun.htmlUrl
                val logRes = api.fetchFailedRunLog(fullName, lastRun.id)
                if (logRes.ok && !logRes.data.isNullOrBlank()) {
                    job.errorLog = logRes.data
                }
            }
            if (job.errorLog.isBlank()) {
                job.errorLog = "Zaman aşımı: APK henüz yayınlanmadı.\nDepo: $fullName"
            }
            log(job, "Zaman aşımı: APK henüz yayınlanmadı.", "Zaman aşımı", 0.85f)
        }

        if (job.deleteAfterDone) {
            val delRes = api.deleteRepo(fullName)
            if (delRes.ok) {
                log(job, "[OK] Geçici gizli depo silindi.")
            } else {
                log(job, "Depo silinemedi (${delRes.error}).")
                tokenStore.addTrackedRepo(fullName)
            }
        } else {
            tokenStore.addTrackedRepo(fullName)
        }
    }
}
