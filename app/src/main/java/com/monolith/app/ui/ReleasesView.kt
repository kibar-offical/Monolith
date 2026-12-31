package com.monolith.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.monolith.app.core.GitHubApi
import com.monolith.app.core.TokenStore
import com.monolith.app.model.ApkAsset
import com.monolith.app.model.ReleaseInfo
import com.monolith.app.model.WorkflowRun
import com.monolith.app.util.ApkFileProvider
import java.io.File
import java.util.concurrent.Executors

/**
 * 02 — YAYINLAR: Obtainium tarzı repo tarayıcı, GitHub Actions durumu ve
 * gizli/açık repo APK indirme + kurulum ekranı.
 */
class ReleasesView(
    context: Context,
    private val tokenStore: TokenStore,
    private val api: GitHubApi
) : ScrollView(context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val repoInput = MonoDesign.inputField(context, "kullanici/repo-adi", mono = true)
    private val chipsRow: LinearLayout
    private val statusText: TextView
    private val resultsContainer: LinearLayout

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

        root.addView(MonoDesign.sectionHeader(context, "02", "OBTAİNIUM MODU", "APK TARAYICI"))

        val searchRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 10) }

            repoInput.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = MonoDesign.dp(context, 8)
            }
            addView(repoInput)
            addView(MonoDesign.primaryButton(context, "TARA", 46).apply {
                layoutParams = LinearLayout.LayoutParams(MonoDesign.dp(context, 84), MonoDesign.dp(context, 46))
                setOnClickListener {
                    val target = repoInput.text.toString().trim()
                    if (target.contains("/")) {
                        tokenStore.addTrackedRepo(target)
                        renderTrackedChips()
                        scanRepo(target)
                    } else {
                        showStatus("Lütfen 'kullanici/repo' formatında gir.")
                    }
                }
            })
        }
        root.addView(searchRow)

        chipsRow = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(chipsRow)

        statusText = TextView(context).apply {
            typeface = MonoDesign.monoTypeface(false)
            textSize = 11f
            setTextColor(MonoDesign.GRAY_TEXT)
            setPadding(0, MonoDesign.dp(context, 8), 0, MonoDesign.dp(context, 8))
        }
        root.addView(statusText)

        resultsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(resultsContainer)

        addView(root)
        renderTrackedChips()

        tokenStore.getTrackedRepos().firstOrNull()?.let { first ->
            repoInput.setText(first)
            scanRepo(first)
        }
    }

    fun scanRepo(fullName: String) {
        val cleaned = fullName.trim()
        if (cleaned.isEmpty()) return
        repoInput.setText(cleaned)
        renderTrackedChips()
        showStatus("Taranıyor: $cleaned ...")
        resultsContainer.removeAllViews()

        executor.execute {
            val runsRes = api.listWorkflowRuns(cleaned)
            val relRes = api.listReleases(cleaned)
            mainHandler.post {
                val runs = runsRes.data.orEmpty()
                val releases = relRes.data.orEmpty()

                if (!runsRes.ok && !relRes.ok) {
                    showStatus("Hata: ${relRes.error ?: runsRes.error ?: "Repo taranamadı"}")
                    return@post
                }

                showStatus("Son tarama: $cleaned  //  ${releases.size} release · ${runs.size} action")

                if (runs.isNotEmpty()) {
                    renderLatestRun(runs.first())
                }

                if (releases.isEmpty()) {
                    resultsContainer.addView(emptyCard("Henüz yayınlanmış bir Release bulunamadı.\nGitHub Actions tamamlandığında APK burada görünecek."))
                } else {
                    releases.forEach { rel ->
                        renderReleaseCard(rel)
                    }
                }
            }
        }
    }

    private fun renderTrackedChips() {
        chipsRow.removeAllViews()
        val tracked = tokenStore.getTrackedRepos()
        if (tracked.isEmpty()) return

        chipsRow.addView(TextView(context).apply {
            text = "TAKİP EDİLEN REPOLAR"
            typeface = MonoDesign.monoTypeface(false)
            textSize = 9.5f
            letterSpacing = 0.08f
            setTextColor(MonoDesign.GRAY_TEXT)
            setPadding(0, MonoDesign.dp(context, 4), 0, MonoDesign.dp(context, 6))
        })

        tracked.take(5).forEach { repo ->
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = MonoDesign.box(MonoDesign.PAPER_ALT, MonoDesign.BLACK, MonoDesign.dp(context, 1))
                setPadding(MonoDesign.dp(context, 10), MonoDesign.dp(context, 8), MonoDesign.dp(context, 10), MonoDesign.dp(context, 8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = MonoDesign.dp(context, 5) }

                addView(TextView(context).apply {
                    text = repo
                    typeface = MonoDesign.monoTypeface(true)
                    textSize = 11.5f
                    setTextColor(MonoDesign.BLACK)
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { scanRepo(repo) }
                })
                addView(TextView(context).apply {
                    text = "TARA"
                    typeface = MonoDesign.monoTypeface(true)
                    textSize = 10f
                    setTextColor(MonoDesign.BLACK)
                    setPadding(MonoDesign.dp(context, 8), MonoDesign.dp(context, 2), MonoDesign.dp(context, 8), MonoDesign.dp(context, 2))
                    setOnClickListener { scanRepo(repo) }
                })
                addView(TextView(context).apply {
                    text = "X"
                    textSize = 12f
                    setTextColor(MonoDesign.GRAY_TEXT)
                    setPadding(MonoDesign.dp(context, 6), MonoDesign.dp(context, 2), MonoDesign.dp(context, 2), MonoDesign.dp(context, 2))
                    setOnClickListener {
                        tokenStore.removeTrackedRepo(repo)
                        renderTrackedChips()
                    }
                })
            }
            chipsRow.addView(row)
        }
    }

    private fun renderLatestRun(run: WorkflowRun) {
        val statusLabel = when {
            run.status != "completed" -> "DERLENİYOR (${run.status.uppercase()})"
            run.conclusion == "success" -> "BAŞARILI"
            run.conclusion.isNotBlank() -> run.conclusion.uppercase()
            else -> run.status.uppercase()
        }
        val inverted = run.conclusion == "success" || run.status != "completed"

        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.box(
                if (inverted) MonoDesign.BLACK else MonoDesign.PURE_WHITE,
                MonoDesign.BLACK,
                MonoDesign.dp(context, 1)
            )
            setPadding(MonoDesign.dp(context, 14), MonoDesign.dp(context, 12), MonoDesign.dp(context, 14), MonoDesign.dp(context, 12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 12) }

            addView(TextView(context).apply {
                text = "SON ACTIONS · #$statusLabel"
                typeface = MonoDesign.monoTypeface(true)
                textSize = 10f
                letterSpacing = 0.1f
                setTextColor(if (inverted) 0xFFB8B8B3.toInt() else MonoDesign.GRAY_TEXT)
            })
            addView(TextView(context).apply {
                text = "${run.name} #${run.runNumber}"
                typeface = MonoDesign.sansTypeface(true)
                textSize = 15f
                setTextColor(if (inverted) MonoDesign.WHITE else MonoDesign.BLACK)
                setPadding(0, MonoDesign.dp(context, 2), 0, MonoDesign.dp(context, 2))
            })
            addView(TextView(context).apply {
                text = run.createdAt.take(16).replace("T", " ")
                typeface = MonoDesign.monoTypeface(false)
                textSize = 10f
                setTextColor(if (inverted) 0xFFB8B8B3.toInt() else MonoDesign.GRAY_TEXT)
            })
        }
        resultsContainer.addView(box)
    }

    private fun renderReleaseCard(rel: ReleaseInfo) {
        val card = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.box(MonoDesign.PURE_WHITE, MonoDesign.BLACK, MonoDesign.dp(context, 2))
            setPadding(MonoDesign.dp(context, 15), MonoDesign.dp(context, 14), MonoDesign.dp(context, 15), MonoDesign.dp(context, 14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 12) }
        }

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(MonoDesign.badge(context, rel.tagName, inverted = true))
            addView(TextView(context).apply {
                text = "  ${rel.publishedAt.take(10)}"
                typeface = MonoDesign.monoTypeface(false)
                textSize = 10f
                setTextColor(MonoDesign.GRAY_TEXT)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            if (rel.htmlUrl.isNotBlank()) {
                addView(TextView(context).apply {
                    text = "WEB"
                    typeface = MonoDesign.monoTypeface(true)
                    textSize = 10f
                    setTextColor(MonoDesign.BLACK)
                    setOnClickListener {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(rel.htmlUrl)))
                    }
                })
            }
        }
        card.addView(topRow)

        card.addView(TextView(context).apply {
            text = rel.name
            typeface = MonoDesign.sansTypeface(true)
            textSize = 16f
            setTextColor(MonoDesign.BLACK)
            setPadding(0, MonoDesign.dp(context, 8), 0, MonoDesign.dp(context, 4))
        })

        if (rel.body.isNotBlank()) {
            card.addView(TextView(context).apply {
                text = rel.body.trim().take(240)
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12.5f
                setLineSpacing(MonoDesign.dp(context, 3).toFloat(), 1f)
                setTextColor(MonoDesign.INK)
                setPadding(0, 0, 0, MonoDesign.dp(context, 10))
            })
        }

        val apks = rel.apkAssets
        if (apks.isEmpty()) {
            card.addView(TextView(context).apply {
                text = "Bu release içinde .apk dosyası bulunmuyor."
                typeface = MonoDesign.monoTypeface(false)
                textSize = 10.5f
                setTextColor(MonoDesign.GRAY_TEXT)
            })
        } else {
            apks.forEach { apk ->
                card.addView(buildApkRow(apk))
            }
        }

        resultsContainer.addView(card)
    }

    private fun buildApkRow(apk: ApkAsset): LinearLayout {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.box(MonoDesign.PAPER_ALT, MonoDesign.BLACK, MonoDesign.dp(context, 1))
            setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 10), MonoDesign.dp(context, 12), MonoDesign.dp(context, 10))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = MonoDesign.dp(context, 8) }
        }

        box.addView(TextView(context).apply {
            text = apk.name
            typeface = MonoDesign.monoTypeface(true)
            textSize = 11.5f
            setTextColor(MonoDesign.BLACK)
        })
        box.addView(TextView(context).apply {
            text = "BOYUT: ${MonoDesign.formatBytes(apk.sizeBytes)}"
            typeface = MonoDesign.monoTypeface(false)
            textSize = 10f
            setTextColor(MonoDesign.GRAY_TEXT)
            setPadding(0, MonoDesign.dp(context, 2), 0, MonoDesign.dp(context, 8))
        })

        val progress = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progress = 0
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                MonoDesign.dp(context, 6)
            ).apply { bottomMargin = MonoDesign.dp(context, 8) }
        }
        box.addView(progress)

        val btn = MonoDesign.primaryButton(context, "APK İNDİR & KUR", 44)
        btn.textSize = 11.5f
        btn.setOnClickListener {
            btn.isEnabled = false
            btn.text = "İNDİRİLİYOR..."
            progress.visibility = View.VISIBLE
            progress.progress = 0

            val safeName = apk.name.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val dest = File(ApkFileProvider.getApkCacheDir(context), safeName)

            executor.execute {
                val res = api.downloadApkAsset(apk, dest) { pct ->
                    mainHandler.post {
                        progress.progress = pct
                        btn.text = "İNDİRİLİYOR %$pct"
                    }
                }
                mainHandler.post {
                    btn.isEnabled = true
                    if (res.ok && res.data != null) {
                        btn.text = "KURULUMU BAŞLAT"
                        showStatus("APK indirildi: ${res.data.name}")
                        try {
                            val installIntent = ApkFileProvider.buildInstallIntent(context, res.data)
                            context.startActivity(installIntent)
                        } catch (e: Exception) {
                            showStatus("Kurulum ekranı açılamadı: ${e.message}")
                        }
                    } else {
                        btn.text = "TEKRAR DENE"
                        showStatus("İndirme hatası: ${res.error}")
                    }
                }
            }
        }
        box.addView(btn)
        return box
    }

    private fun emptyCard(message: String): TextView {
        return TextView(context).apply {
            text = message
            typeface = MonoDesign.monoTypeface(false)
            textSize = 11.5f
            setLineSpacing(MonoDesign.dp(context, 4).toFloat(), 1f)
            setTextColor(MonoDesign.GRAY_TEXT)
            background = MonoDesign.box(MonoDesign.PURE_WHITE, MonoDesign.HAIRLINE, MonoDesign.dp(context, 1))
            setPadding(MonoDesign.dp(context, 16), MonoDesign.dp(context, 18), MonoDesign.dp(context, 16), MonoDesign.dp(context, 18))
        }
    }

    private fun showStatus(msg: String) {
        statusText.text = "$msg"
    }
}
