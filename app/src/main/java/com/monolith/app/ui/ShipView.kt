package com.monolith.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.monolith.app.core.GitHubApi
import com.monolith.app.core.KeystoreSecretHelper
import com.monolith.app.core.TokenStore
import com.monolith.app.model.RepoInfo
import com.monolith.app.model.UploadFileItem
import java.util.concurrent.Executors

/**
 * 01 — GÖNDER: Sıfır karmaşa ile Repo seçimi/oluşturma (Gizli/Açık),
 * dosya veya otomatik YML ekleme, açıklama yazma ve tek tıkla gönderip derleme.
 */
class ShipView(
    context: Context,
    private val tokenStore: TokenStore,
    private val api: GitHubApi,
    private val onPickFiles: () -> Unit,
    private val onShippedOpenReleases: (fullName: String) -> Unit
) : ScrollView(context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var isNewRepoMode = true
    private var selectedRepo: RepoInfo? = null
    private var cachedRepos: List<RepoInfo> = emptyList()
    private val uploadedFiles = mutableListOf<UploadFileItem>()
    private var generatedYmlName: String? = null
    private var generatedYmlContent: String? = null

    private val existingRepoPanel: LinearLayout
    private val newRepoPanel: LinearLayout
    private val selectedRepoLabel: TextView
    private val filesContainer: LinearLayout
    private val ymlBadgeView: TextView
    private val logBox: TextView
    private val shipButton: TextView

    private val newRepoNameInput = MonoDesign.inputField(context, "ornek-uygulama", mono = true)
    private val newRepoDescInput = MonoDesign.inputField(context, "Kısa repo açıklaması")
    private val branchInput = MonoDesign.inputField(context, "main", mono = true).apply { setText("main") }
    private val commitDescInput = MonoDesign.inputField(
        context,
        "Bu sürümde neler değişti? (Commit & Release açıklaması)",
        singleLine = false,
        minLines = 3
    )

    private val privacySwitch: MonoDesign.BinarySwitch
    private val modeSwitch: MonoDesign.BinarySwitch

    private val stepBadges = mutableListOf<TextView>()

    init {
        setBackgroundColor(MonoDesign.WHITE)
        isFillViewport = true

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 8),
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 28)
            )
        }

        // Canlı süreç şeridi
        val pipelineRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = MonoDesign.dp(context, 8)
                bottomMargin = MonoDesign.dp(context, 4)
            }
        }
        listOf("01 REPO", "02 YÜKLE", "03 DERLE", "04 APK").forEachIndexed { idx, step ->
            val b = TextView(context).apply {
                text = step
                typeface = MonoDesign.monoTypeface(true)
                textSize = 9.5f
                letterSpacing = 0.06f
                gravity = Gravity.CENTER
                setTextColor(MonoDesign.GRAY_TEXT)
                background = MonoDesign.box(MonoDesign.PAPER_ALT, MonoDesign.HAIRLINE, MonoDesign.dp(context, 1))
                setPadding(MonoDesign.dp(context, 4), MonoDesign.dp(context, 7), MonoDesign.dp(context, 4), MonoDesign.dp(context, 7))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < 3) rightMargin = MonoDesign.dp(context, 4)
                }
            }
            stepBadges.add(b)
            pipelineRow.addView(b)
        }
        root.addView(pipelineRow)

        // 01 · REPO
        root.addView(MonoDesign.sectionHeader(context, "01", "REPOSİTORY", "GİZLİ / AÇIK"))
        modeSwitch = MonoDesign.BinarySwitch(
            context = context,
            leftLabel = "YENİ REPO",
            rightLabel = "MEVCUT REPO",
            initialLeftSelected = true
        ) { isNew ->
            isNewRepoMode = isNew
            updateRepoPanels()
        }
        root.addView(modeSwitch, lpBottom(10))

        // Yeni repo paneli
        newRepoPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.box(MonoDesign.PURE_WHITE, MonoDesign.BLACK, MonoDesign.dp(context, 1))
            setPadding(
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 14)
            )
        }
        newRepoPanel.addView(smallLabel("REPO ADI"))
        newRepoPanel.addView(newRepoNameInput, lpBottom(10))
        newRepoPanel.addView(smallLabel("GÖRÜNÜRLÜK"))
        privacySwitch = MonoDesign.BinarySwitch(
            context = context,
            leftLabel = "GİZLİ (PRIVATE)",
            rightLabel = "AÇIK (PUBLIC)",
            initialLeftSelected = true
        ) {}
        newRepoPanel.addView(privacySwitch, lpBottom(10))
        newRepoPanel.addView(smallLabel("AÇIKLAMA (OPSİYONEL)"))
        newRepoPanel.addView(newRepoDescInput)
        root.addView(newRepoPanel, lpBottom(4))

        // Mevcut repo paneli
        existingRepoPanel = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.box(MonoDesign.PURE_WHITE, MonoDesign.BLACK, MonoDesign.dp(context, 1))
            setPadding(
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 14)
            )
            visibility = View.GONE
        }
        selectedRepoLabel = TextView(context).apply {
            text = "Repo seçilmedi"
            typeface = MonoDesign.monoTypeface(true)
            textSize = 13f
            setTextColor(MonoDesign.BLACK)
            setPadding(0, 0, 0, MonoDesign.dp(context, 10))
        }
        existingRepoPanel.addView(selectedRepoLabel)
        val pickRepoBtn = MonoDesign.secondaryButton(context, "REPOLARIMI LİSTELE & SEÇ", 42).apply {
            setOnClickListener { openRepoPicker() }
        }
        existingRepoPanel.addView(pickRepoBtn)
        root.addView(existingRepoPanel, lpBottom(4))

        // Branch satırı
        val branchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = MonoDesign.dp(context, 8) }
            addView(TextView(context).apply {
                text = "HEDEF BRANCH"
                typeface = MonoDesign.monoTypeface(false)
                textSize = 10f
                letterSpacing = 0.08f
                setTextColor(MonoDesign.GRAY_TEXT)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            branchInput.layoutParams = LinearLayout.LayoutParams(MonoDesign.dp(context, 120), LinearLayout.LayoutParams.WRAP_CONTENT)
            addView(branchInput)
        }
        root.addView(branchRow)

        // 02 · DOSYA & YML
        root.addView(MonoDesign.sectionHeader(context, "02", "DOSYA & YML", ".github/workflows"))

        val actionRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = lpBottom(10)
        }
        val autoYmlBtn = MonoDesign.primaryButton(context, "+ OTOMATİK YML", 46).apply {
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 46), 1f).apply {
                rightMargin = MonoDesign.dp(context, 6)
            }
            setOnClickListener { openYmlBuilder() }
        }
        val pickFileBtn = MonoDesign.secondaryButton(context, "DOSYA / .YML SEÇ", 46).apply {
            textSize = 11f
            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 46), 1f).apply {
                leftMargin = MonoDesign.dp(context, 6)
            }
            setOnClickListener { onPickFiles() }
        }
        actionRow.addView(autoYmlBtn)
        actionRow.addView(pickFileBtn)
        root.addView(actionRow)

        ymlBadgeView = TextView(context).apply {
            typeface = MonoDesign.monoTypeface(true)
            textSize = 11f
            setTextColor(MonoDesign.WHITE)
            background = MonoDesign.box(MonoDesign.BLACK)
            setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 10), MonoDesign.dp(context, 12), MonoDesign.dp(context, 10))
            visibility = View.GONE
            layoutParams = lpBottom(8)
            setOnClickListener { openYmlBuilder() }
        }
        root.addView(ymlBadgeView)

        filesContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(filesContainer)
        renderFiles()

        // 03 · AÇIKLAMA & GÖNDER
        root.addView(MonoDesign.sectionHeader(context, "03", "AÇIKLAMA & GÖNDER", "TEK TIK"))
        root.addView(commitDescInput, lpBottom(14))

        shipButton = MonoDesign.primaryButton(context, "GÖNDER & DERLE", 58).apply {
            textSize = 14f
            setOnClickListener { executeShip() }
        }
        root.addView(shipButton, lpBottom(12))

        logBox = TextView(context).apply {
            typeface = MonoDesign.monoTypeface(false)
            textSize = 11f
            setLineSpacing(MonoDesign.dp(context, 4).toFloat(), 1f)
            setTextColor(MonoDesign.BLACK)
            background = MonoDesign.box(MonoDesign.PAPER_ALT, MonoDesign.BLACK, MonoDesign.dp(context, 1))
            setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 10), MonoDesign.dp(context, 12), MonoDesign.dp(context, 10))
            visibility = View.GONE
        }
        root.addView(logBox)

        addView(root)
    }

    fun addPickedFiles(items: List<Pair<Uri, String>>) {
        items.forEach { (uri, displayName) ->
            val targetPath = if (displayName.endsWith(".yml", true) || displayName.endsWith(".yaml", true)) {
                ".github/workflows/$displayName"
            } else {
                displayName
            }
            uploadedFiles.add(UploadFileItem(uri = uri, displayName = displayName, targetPath = targetPath))
        }
        renderFiles()
    }

    private fun openYmlBuilder() {
        val projectTitle = if (isNewRepoMode) {
            newRepoNameInput.text.toString().ifBlank { "Monolith App" }
        } else {
            selectedRepo?.name ?: "Monolith App"
        }
        YmlBuilderDialog.show(
            context = context,
            defaultName = projectTitle,
            defaultBranch = branchInput.text.toString().ifBlank { "main" },
            defaultDescription = commitDescInput.text.toString(),
            initialContent = generatedYmlContent
        ) { fileName, content ->
            generatedYmlName = fileName
            generatedYmlContent = content
            ymlBadgeView.visibility = View.VISIBLE
            ymlBadgeView.text = "OTOMATİK YML HAZIR: .github/workflows/$fileName  [DÜZENLE]"
        }
    }

    private fun renderFiles() {
        filesContainer.removeAllViews()
        if (uploadedFiles.isEmpty()) {
            filesContainer.addView(TextView(context).apply {
                text = "Ekli dosya yok. Yukarıdan otomatik YML oluşturabilir veya telefondan dosya seçebilirsin."
                typeface = MonoDesign.monoTypeface(false)
                textSize = 10.5f
                setTextColor(MonoDesign.GRAY_TEXT)
                setPadding(0, MonoDesign.dp(context, 4), 0, MonoDesign.dp(context, 6))
            })
            return
        }
        uploadedFiles.forEachIndexed { idx, item ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = MonoDesign.box(MonoDesign.PURE_WHITE, MonoDesign.HAIRLINE, MonoDesign.dp(context, 1))
                setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 9), MonoDesign.dp(context, 10), MonoDesign.dp(context, 9))
                layoutParams = lpBottom(6)

                addView(TextView(context).apply {
                    text = item.targetPath
                    typeface = MonoDesign.monoTypeface(false)
                    textSize = 11f
                    setTextColor(MonoDesign.BLACK)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                addView(TextView(context).apply {
                    text = "SİL"
                    typeface = MonoDesign.monoTypeface(true)
                    textSize = 10f
                    setTextColor(MonoDesign.BLACK)
                    setPadding(MonoDesign.dp(context, 8), MonoDesign.dp(context, 4), MonoDesign.dp(context, 4), MonoDesign.dp(context, 4))
                    setOnClickListener {
                        uploadedFiles.removeAt(idx)
                        renderFiles()
                    }
                })
            }
            filesContainer.addView(row)
        }
    }

    private fun updateRepoPanels() {
        newRepoPanel.visibility = if (isNewRepoMode) View.VISIBLE else View.GONE
        existingRepoPanel.visibility = if (isNewRepoMode) View.GONE else View.VISIBLE
    }

    private fun openRepoPicker() {
        if (!tokenStore.hasToken()) {
            appendLog("Önce KASA sekmesinden GitHub token'ını ekle.")
            return
        }
        appendLog("Repolar GitHub'dan getiriliyor...")
        executor.execute {
            val res = api.listRepos()
            mainHandler.post {
                if (!res.ok || res.data == null) {
                    appendLog("Hata: ${res.error ?: "Repolar alınamadı"}")
                    return@post
                }
                cachedRepos = res.data
                showRepoPickerDialog(cachedRepos)
            }
        }
    }

    private fun showRepoPickerDialog(repos: List<RepoInfo>) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.box(MonoDesign.WHITE, MonoDesign.BLACK, MonoDesign.dp(context, 2))
        }
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(MonoDesign.BLACK)
            setPadding(MonoDesign.dp(context, 16), MonoDesign.dp(context, 14), MonoDesign.dp(context, 16), MonoDesign.dp(context, 14))
            addView(TextView(context).apply {
                text = "REPO SEÇ (${repos.size})"
                typeface = MonoDesign.monoTypeface(true)
                textSize = 12f
                letterSpacing = 0.12f
                setTextColor(MonoDesign.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "X"
                textSize = 16f
                setTextColor(MonoDesign.WHITE)
                setOnClickListener { dialog.dismiss() }
            })
        })

        val scroll = ScrollView(context)
        val list = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 12), MonoDesign.dp(context, 12), MonoDesign.dp(context, 12))
        }
        repos.forEach { repo ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = MonoDesign.box(MonoDesign.PURE_WHITE, MonoDesign.BLACK, MonoDesign.dp(context, 1))
                setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 12), MonoDesign.dp(context, 12), MonoDesign.dp(context, 12))
                layoutParams = lpBottom(8)
                setOnClickListener {
                    selectedRepo = repo
                    selectedRepoLabel.text = "${repo.fullName}  [${if (repo.isPrivate) "GİZLİ" else "AÇIK"}]"
                    branchInput.setText(repo.defaultBranch.ifBlank { "main" })
                    dialog.dismiss()
                }
                addView(LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    addView(TextView(context).apply {
                        text = repo.name
                        typeface = MonoDesign.sansTypeface(true)
                        textSize = 14f
                        setTextColor(MonoDesign.BLACK)
                    })
                    if (repo.description.isNotBlank()) {
                        addView(TextView(context).apply {
                            text = repo.description
                            typeface = MonoDesign.sansTypeface(false)
                            textSize = 11f
                            maxLines = 1
                            setTextColor(MonoDesign.GRAY_TEXT)
                        })
                    }
                })
                addView(MonoDesign.badge(context, if (repo.isPrivate) "GİZLİ" else "AÇIK", inverted = repo.isPrivate))
            }
            list.addView(card)
        }
        scroll.addView(list)
        root.addView(scroll)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.92).toInt(),
                (context.resources.displayMetrics.heightPixels * 0.72).toInt()
            )
        }
        dialog.show()
    }

    private fun executeShip() {
        if (!tokenStore.hasToken()) {
            appendLog("Önce KASA sekmesinden GitHub token'ını ekle.")
            return
        }
        val branch = branchInput.text.toString().trim().ifBlank { "main" }
        val commitMsg = commitDescInput.text.toString().trim().ifBlank { "Monolith ile gönderildi" }

        val filesToSend = mutableListOf<UploadFileItem>()
        val yName = generatedYmlName
        val yContent = generatedYmlContent
        if (!yName.isNullOrBlank() && !yContent.isNullOrBlank()) {
            filesToSend.add(
                UploadFileItem(
                    uri = null,
                    displayName = yName,
                    targetPath = ".github/workflows/$yName",
                    bytes = yContent.toByteArray(Charsets.UTF_8)
                )
            )
        }
        filesToSend.addAll(uploadedFiles)

        if (isNewRepoMode && newRepoNameInput.text.toString().trim().isEmpty()) {
            appendLog("Yeni repo için bir isim yazmalısın.")
            return
        }
        if (!isNewRepoMode && selectedRepo == null) {
            appendLog("Lütfen önce mevcut bir repo seç.")
            return
        }
        if (filesToSend.isEmpty()) {
            appendLog("En az bir dosya seç veya otomatik YML oluştur.")
            return
        }

        shipButton.isEnabled = false
        shipButton.text = "İŞLEM YAPILIYOR..."
        logBox.text = ""
        logBox.visibility = View.VISIBLE
        setActiveStep(0)

        executor.execute {
            try {
                // 1) Repo oluştur veya seçileni kullan
                val targetFullName: String
                val targetBranch: String
                if (isNewRepoMode) {
                    val repoName = newRepoNameInput.text.toString().trim()
                    val repoDesc = newRepoDescInput.text.toString().trim().ifBlank { commitMsg }
                    val isPrivate = privacySwitch.isLeftSelected()
                    postLog("01 · Repo oluşturuluyor: $repoName (${if (isPrivate) "GİZLİ" else "AÇIK"})...")
                    val created = api.createRepo(repoName, repoDesc, isPrivate, autoInit = true)
                    if (!created.ok || created.data == null) {
                        postLog("HATA: ${created.error}")
                        finishShip()
                        return@execute
                    }
                    targetFullName = created.data.fullName
                    targetBranch = created.data.defaultBranch.ifBlank { branch }
                    postLog("[OK] Repo hazır: $targetFullName")
                    // GitHub'ın ilk commit'i tamamlaması için kısa bekleme
                    Thread.sleep(1200)
                } else {
                    val r = selectedRepo!!
                    targetFullName = r.fullName
                    targetBranch = branch
                    postLog("01 · Hedef repo: $targetFullName ($targetBranch)")
                }

                // Repoyu otomatik olarak Obtainium tarzı takip listesine ekle
                tokenStore.addTrackedRepo(targetFullName)

                // 2) Dosyaları aç (zip ise içini çıkar, keystore'u Secrets'a taşı) ve repoya yükle
                mainHandler.post { setActiveStep(1) }
                val uploadQueue = mutableListOf<KeystoreSecretHelper.ExtractedEntry>()
                filesToSend.forEach { item ->
                    val data = item.bytes ?: item.uri?.let { u ->
                        context.contentResolver.openInputStream(u)?.use { it.readBytes() }
                    }
                    if (data == null) {
                        postLog("ATLANDI (okunamadı): ${item.displayName}")
                        return@forEach
                    }
                    val extracted = KeystoreSecretHelper.prepareEntriesForRepo(
                        api = api,
                        targetFullName = targetFullName,
                        displayName = item.displayName,
                        defaultTargetPath = item.targetPath,
                        data = data,
                        onLog = { msg -> postLog(msg) }
                    )
                    uploadQueue.addAll(extracted)
                }

                // Aynı path birden fazla geldiyse sonuncusunu tut
                val uniqueQueue = linkedMapOf<String, ByteArray>()
                uploadQueue.forEach { uniqueQueue[it.targetPath] = it.bytes }
                val finalList = uniqueQueue.entries.toList()

                if (finalList.isEmpty()) {
                    postLog("Yüklenecek dosya bulunamadı.")
                } else {
                    var okCount = 0
                    finalList.forEachIndexed { idx, (targetPath, fileBytes) ->
                        postLog("02 · Yükleniyor (${idx + 1}/${finalList.size}): $targetPath")
                        val up = api.putFile(targetFullName, targetPath, fileBytes, commitMsg, targetBranch)
                        if (!up.ok) {
                            postLog("HATA ($targetPath): ${up.error}")
                        } else {
                            okCount++
                        }
                    }
                    postLog("[OK] $okCount / ${finalList.size} dosya repoya yüklendi.")
                }

                // 3) Actions derleme tetiklendi mi kontrol et
                mainHandler.post { setActiveStep(2) }
                postLog("03 · GitHub Actions kontrol ediliyor...")
                Thread.sleep(1500)
                val runs = api.listWorkflowRuns(targetFullName)
                if (runs.ok && !runs.data.isNullOrEmpty()) {
                    val latest = runs.data.first()
                    postLog("[OK] İş akışı: ${latest.name} #${latest.runNumber} [${latest.status}]")
                } else {
                    postLog("İş akışı kuyruğa giriyor. YAYINLAR sekmesinden takip edebilirsin.")
                }

                mainHandler.post {
                    setActiveStep(3)
                    finishShip()
                    onShippedOpenReleases(targetFullName)
                }
            } catch (e: Exception) {
                postLog("HATA: ${e.message}")
                finishShip()
            }
        }
    }

    private fun finishShip() {
        mainHandler.post {
            shipButton.isEnabled = true
            shipButton.text = "GÖNDER & DERLE"
        }
    }

    private fun setActiveStep(index: Int) {
        stepBadges.forEachIndexed { i, tv ->
            val active = i <= index
            tv.setTextColor(if (active) MonoDesign.WHITE else MonoDesign.GRAY_TEXT)
            tv.background = MonoDesign.box(
                if (active) MonoDesign.BLACK else MonoDesign.PAPER_ALT,
                if (active) MonoDesign.BLACK else MonoDesign.HAIRLINE,
                MonoDesign.dp(context, 1)
            )
        }
    }

    private fun postLog(line: String) {
        mainHandler.post { appendLog(line) }
    }

    private fun appendLog(line: String) {
        logBox.visibility = View.VISIBLE
        val prev = logBox.text?.toString().orEmpty()
        logBox.text = if (prev.isBlank()) "$line" else "$prev\n$line"
    }

    private fun smallLabel(text: String): TextView = TextView(context).apply {
        this.text = text
        typeface = MonoDesign.monoTypeface(false)
        textSize = 10f
        letterSpacing = 0.08f
        setTextColor(MonoDesign.GRAY_TEXT)
        setPadding(0, 0, 0, MonoDesign.dp(context, 5))
    }

    private fun lpBottom(dp: Int): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = MonoDesign.dp(context, dp) }
    }
}
