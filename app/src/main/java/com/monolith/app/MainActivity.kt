package com.monolith.app

import android.app.Activity
import android.app.Dialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.monolith.app.core.BuildManager
import com.monolith.app.core.GitHubApi
import com.monolith.app.core.TokenStore
import com.monolith.app.ui.AuthView
import com.monolith.app.ui.MorpheFilePickerDialog
import com.monolith.app.ui.MonoDesign
import com.monolith.app.ui.QuickBuildView
import com.monolith.app.ui.FountainPenBackdropView
import com.monolith.app.ui.ReleasesView
import com.monolith.app.ui.ReposView
import com.monolith.app.ui.SemicircleBuildButton
import com.monolith.app.ui.ShipView
import com.monolith.app.ui.WaterRevealView
import com.monolith.app.util.ApkFileProvider

/**
 * MONOLITH — Sade, modern, çift temalı (Siyah-Beyaz / Renkli) GitHub - APK uygulaması.
 * Sağ üstte canlı paralel derleme sayacı ve alt ortada tek-akış su geçişli yarım daire tuşu.
 */
class MainActivity : Activity() {

    private lateinit var tokenStore: TokenStore
    private lateinit var api: GitHubApi

    private lateinit var rootOverlayFrame: FrameLayout
    private lateinit var contentFrame: FrameLayout
    private lateinit var jobsBadge: TextView
    private lateinit var quickBuildButton: SemicircleBuildButton
    private lateinit var waterRevealView: WaterRevealView
    private val tabButtons = mutableListOf<TextView>()

    private var shipView: ShipView? = null
    private var reposView: ReposView? = null
    private var releasesView: ReleasesView? = null
    private var quickBuildView: QuickBuildView? = null

    private var activeTab = 0
    private var isTransitioning = false
    private var lastBackPressMs = 0L

    private val jobsListener: () -> Unit = { updateJobsBadge() }

    companion object {
        private const val REQ_PICK_FILES = 4012
        private const val REQ_QUICK_PICK_FILES = 4013
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        tokenStore = TokenStore(this)
        MonoDesign.applyTheme(tokenStore.isColorTheme(), tokenStore.isSharpCorners())
        MonoDesign.animationsEnabled = tokenStore.isAnimationsEnabled()
        api = GitHubApi { tokenStore.getToken() }
        BuildManager.init(this, api, tokenStore)

        rootOverlayFrame = FrameLayout(this).apply {
            setBackgroundColor(MonoDesign.CANVAS)
        }

        val mainColumn = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(MonoDesign.CANVAS)
        }

        // Üst sade başlık çubuğu + sağ üstte canlı derleme göstergesi
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(MonoDesign.SURFACE)
            val sbId = resources.getIdentifier("status_bar_height", "dimen", "android")
            val sbHeight = if (sbId > 0) resources.getDimensionPixelSize(sbId) else 0
            setPadding(
                MonoDesign.dp(this@MainActivity, 18),
                sbHeight + MonoDesign.dp(this@MainActivity, 10),
                MonoDesign.dp(this@MainActivity, 16),
                MonoDesign.dp(this@MainActivity, 12)
            )
            addView(TextView(this@MainActivity).apply {
                text = "Monolith"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 19f
                setTextColor(MonoDesign.INK_PRIMARY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            jobsBadge = TextView(this@MainActivity).apply {
                typeface = MonoDesign.displayTypeface(true)
                textSize = 11.5f
                setTextColor(MonoDesign.TEXT_MUTED)
                background = MonoDesign.rounded(this@MainActivity, MonoDesign.SURFACE_ALT, radiusDp = 20)
                setPadding(
                    MonoDesign.dp(this@MainActivity, 12),
                    MonoDesign.dp(this@MainActivity, 6),
                    MonoDesign.dp(this@MainActivity, 12),
                    MonoDesign.dp(this@MainActivity, 6)
                )
                setOnClickListener { openJobsDialog() }
            }
            addView(jobsBadge)
        }
        mainColumn.addView(topBar)
        mainColumn.addView(MonoDesign.divider(this, MonoDesign.BORDER, 1))

        val bodyWrapper = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        contentFrame = FrameLayout(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        bodyWrapper.addView(FountainPenBackdropView(this), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))
        bodyWrapper.addView(contentFrame)

        // Alt ortadaki yarım daire Hızlı Derle tuşu
        quickBuildButton = SemicircleBuildButton(this).apply {
            setOnClickListener { openQuickBuildWithWater() }
        }
        val semiLp = FrameLayout.LayoutParams(
            MonoDesign.dp(this, 166),
            MonoDesign.dp(this, 86),
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        )
        bodyWrapper.addView(quickBuildButton, semiLp)

        mainColumn.addView(bodyWrapper)

        // Alt sade navigasyon çubuğu
        mainColumn.addView(MonoDesign.divider(this, MonoDesign.BORDER, 1))
        val tabBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(MonoDesign.SURFACE)
            setPadding(
                MonoDesign.dp(this@MainActivity, 8),
                MonoDesign.dp(this@MainActivity, 6),
                MonoDesign.dp(this@MainActivity, 8),
                MonoDesign.dp(this@MainActivity, 6)
            )
        }
        val showReleases = tokenStore.isShowReleasesTab()
        val tabDefs = if (showReleases) {
            listOf(0 to "Gönder", 3 to "Repolar", 1 to "APK'lar", 2 to "Ayarlar")
        } else {
            listOf(0 to "Gönder", 3 to "Repolar", 2 to "Ayarlar")
        }
        tabDefs.forEachIndexed { pos, (idx, label) ->
            val btn = TextView(this).apply {
                text = label
                typeface = MonoDesign.displayTypeface(true)
                textSize = 13f
                gravity = Gravity.CENTER
                layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(this@MainActivity, 44), 1f).apply {
                    if (pos < tabDefs.size - 1) rightMargin = MonoDesign.dp(this@MainActivity, 6)
                }
                setOnClickListener { switchTab(idx) }
            }
            tabButtons.add(btn)
            tabBar.addView(btn)
        }
        mainColumn.addView(tabBar)

        rootOverlayFrame.addView(mainColumn, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        waterRevealView = WaterRevealView(this)
        rootOverlayFrame.addView(waterRevealView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        setContentView(rootOverlayFrame)
        updateJobsBadge()

        switchTab(if (tokenStore.hasToken()) 0 else 2)
    }

    override fun onResume() {
        super.onResume()
        BuildManager.addListener(jobsListener)
        updateJobsBadge()
    }

    override fun onPause() {
        super.onPause()
        BuildManager.removeListener(jobsListener)
    }

    private fun updateJobsBadge() {
        val running = BuildManager.getRunningCount()
        val ready = BuildManager.getReadyCount()
        when {
            running > 0 -> {
                jobsBadge.text = "$running derleniyor"
                jobsBadge.setTextColor(MonoDesign.SURFACE)
                jobsBadge.background = MonoDesign.rounded(this, MonoDesign.INK_PRIMARY, radiusDp = 20)
            }
            ready > 0 -> {
                jobsBadge.text = "$ready APK hazır"
                jobsBadge.setTextColor(MonoDesign.SURFACE)
                jobsBadge.background = MonoDesign.rounded(this, MonoDesign.STATUS_OK, radiusDp = 20)
            }
            tokenStore.hasToken() && !tokenStore.getUsername().isNullOrBlank() -> {
                jobsBadge.text = "@${tokenStore.getUsername()}"
                jobsBadge.setTextColor(MonoDesign.TEXT_MUTED)
                jobsBadge.background = MonoDesign.rounded(this, MonoDesign.SURFACE_ALT, radiusDp = 20)
            }
            else -> {
                jobsBadge.text = "Token ekle"
                jobsBadge.setTextColor(MonoDesign.TEXT_MUTED)
                jobsBadge.background = MonoDesign.rounded(this, MonoDesign.SURFACE_ALT, radiusDp = 20)
            }
        }
    }

    private fun openJobsDialog() {
        val jobs = BuildManager.getJobs()
        if (jobs.isEmpty()) {
            switchTab(2)
            return
        }

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.rounded(this@MainActivity, MonoDesign.SURFACE, radiusDp = 18, strokeColor = MonoDesign.BORDER, strokeDp = 1)
            setPadding(MonoDesign.dp(this@MainActivity, 16), MonoDesign.dp(this@MainActivity, 16), MonoDesign.dp(this@MainActivity, 16), MonoDesign.dp(this@MainActivity, 16))
        }
        root.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, MonoDesign.dp(this@MainActivity, 10))
            addView(TextView(this@MainActivity).apply {
                text = "Derlemelerim (${jobs.size})"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 16f
                setTextColor(MonoDesign.INK_PRIMARY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Kapat"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 13f
                setTextColor(MonoDesign.TEXT_MUTED)
                setOnClickListener { dialog.dismiss() }
            })
        })

        val scroll = ScrollView(this)
        val list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        jobs.forEach { job ->
            val card = MonoDesign.card(this, fill = MonoDesign.SURFACE_ALT, border = MonoDesign.BORDER, paddingDp = 12).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = MonoDesign.dp(this@MainActivity, 8) }

                addView(TextView(this@MainActivity).apply {
                    text = job.title
                    typeface = MonoDesign.displayTypeface(true)
                    textSize = 13.5f
                    setTextColor(MonoDesign.INK_PRIMARY)
                })
                addView(TextView(this@MainActivity).apply {
                    text = job.stageText
                    typeface = MonoDesign.sansTypeface(false)
                    textSize = 12f
                    setTextColor(
                        when (job.state) {
                            BuildManager.JobState.READY -> MonoDesign.STATUS_OK
                            BuildManager.JobState.FAILED -> MonoDesign.STATUS_ERR
                            BuildManager.JobState.RUNNING -> MonoDesign.TEXT_MUTED
                        }
                    )
                    setPadding(0, MonoDesign.dp(this@MainActivity, 2), 0, 0)
                })
                if (job.state == BuildManager.JobState.READY && job.apkFile != null) {
                    val row = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = MonoDesign.dp(this@MainActivity, 8) }
                        addView(MonoDesign.primaryButton(this@MainActivity, "Kur", 38).apply {
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(this@MainActivity, 38), 1.1f).apply {
                                rightMargin = MonoDesign.dp(this@MainActivity, 6)
                            }
                            setOnClickListener {
                                job.apkFile?.let { file ->
                                    startActivity(ApkFileProvider.buildInstallIntent(this@MainActivity, file))
                                }
                                dialog.dismiss()
                            }
                        })
                        addView(MonoDesign.secondaryButton(this@MainActivity, "Kaydet", 38).apply {
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(this@MainActivity, 38), 1f).apply {
                                rightMargin = MonoDesign.dp(this@MainActivity, 6)
                            }
                            setOnClickListener {
                                val res = BuildManager.saveJobApk(this@MainActivity, job.id)
                                Toast.makeText(
                                    this@MainActivity,
                                    if (res != null) "Kaydedildi: $res" else "Kaydedilemedi.",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        })
                        addView(MonoDesign.secondaryButton(this@MainActivity, "Sil", 38).apply {
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(this@MainActivity, 38), 0.75f)
                            setOnClickListener {
                                BuildManager.deleteJob(job.id)
                                dialog.dismiss()
                                openJobsDialog()
                            }
                        })
                    }
                    addView(row)
                } else if (job.state == BuildManager.JobState.FAILED) {
                    val failRow = LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = MonoDesign.dp(this@MainActivity, 8) }

                        addView(MonoDesign.primaryButton(this@MainActivity, "Hata Kaydı", 36).apply {
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(this@MainActivity, 36), 1.4f).apply {
                                rightMargin = MonoDesign.dp(this@MainActivity, 6)
                            }
                            setOnClickListener {
                                BuildManager.showErrorLogDialog(this@MainActivity, job)
                            }
                        })
                        addView(MonoDesign.secondaryButton(this@MainActivity, "Sil", 36).apply {
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(this@MainActivity, 36), 0.7f)
                            setOnClickListener {
                                BuildManager.deleteJob(job.id)
                                dialog.dismiss()
                                openJobsDialog()
                            }
                        })
                    }
                    addView(failRow)
                }
            }
            list.addView(card)
        }
        scroll.addView(list)
        root.addView(scroll)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (resources.displayMetrics.widthPixels * 0.90).toInt(),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
    }

    /**
     * Tek akış, sıfır çift-açılış su dalgası geçişi:
     * Ekran tamamen dalgayla örtüldüğü anda arkada görünür yapılır ve dalga tek seferde eriyip gider.
     */
    private fun openQuickBuildWithWater() {
        if (isTransitioning) return
        isTransitioning = true

        val qb = quickBuildView ?: QuickBuildView(
            context = this,
            tokenStore = tokenStore,
            api = api,
            onPickFiles = { launchFilePicker(REQ_QUICK_PICK_FILES) },
            onClose = { closeQuickBuildWithWater() }
        ).also { quickBuildView = it }

        if (qb.parent == null) {
            qb.visibility = View.INVISIBLE
            rootOverlayFrame.addView(qb, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            ))
        }

        if (tokenStore.isAnimationsEnabled()) {
            waterRevealView.bringToFront()
            waterRevealView.startReveal(
                onCovered = {
                    qb.visibility = View.VISIBLE
                    qb.alpha = 1f
                    qb.translationY = 0f
                    qb.bringToFront()
                    waterRevealView.bringToFront()
                },
                onFinished = {
                    isTransitioning = false
                }
            )
        } else {
            qb.visibility = View.VISIBLE
            qb.alpha = 1f
            qb.translationY = 0f
            qb.bringToFront()
            isTransitioning = false
        }
    }

    private fun closeQuickBuildWithWater() {
        if (isTransitioning) return
        val qb = quickBuildView ?: return
        isTransitioning = true

        if (tokenStore.isAnimationsEnabled()) {
            waterRevealView.bringToFront()
            waterRevealView.startReveal(
                onCovered = {
                    qb.visibility = View.GONE
                    qb.alpha = 1f
                    qb.translationY = 0f
                    waterRevealView.bringToFront()
                },
                onFinished = {
                    isTransitioning = false
                }
            )
        } else {
            qb.visibility = View.GONE
            isTransitioning = false
        }
    }

    private fun switchTab(index: Int) {
        activeTab = index
        tabButtons.forEachIndexed { i, btn ->
            val active = (btn.tag as? Int) == activeTab
            btn.background = if (active) {
                MonoDesign.rounded(this, MonoDesign.INK_PRIMARY, radiusDp = 12)
            } else {
                MonoDesign.rounded(this, MonoDesign.SURFACE, radiusDp = 12)
            }
            btn.setTextColor(if (active) MonoDesign.SURFACE else MonoDesign.TEXT_MUTED)
        }

        quickBuildButton.visibility = if (index == 2) View.GONE else View.VISIBLE

        contentFrame.removeAllViews()
        if (tokenStore.isAnimationsEnabled()) {
            contentFrame.alpha = 0f
            contentFrame.translationY = MonoDesign.dp(this, 10).toFloat()
            contentFrame.animate().alpha(1f).translationY(0f).setDuration(180L).start()
        }
        when (index) {
            0 -> {
                val view = shipView ?: ShipView(
                    context = this,
                    tokenStore = tokenStore,
                    api = api,
                    onPickFiles = { launchFilePicker(REQ_PICK_FILES) },
                    onShippedOpenReleases = { fullName ->
                        switchTab(1)
                        releasesView?.scanRepo(fullName)
                    }
                ).also {
                    it.clipToPadding = false
                    it.setPadding(0, 0, 0, MonoDesign.dp(this, 96))
                    shipView = it
                }
                contentFrame.addView(view)
            }
            1 -> {
                val view = releasesView ?: ReleasesView(
                    context = this,
                    tokenStore = tokenStore,
                    api = api
                ).also {
                    it.clipToPadding = false
                    it.setPadding(0, 0, 0, MonoDesign.dp(this, 96))
                    releasesView = it
                }
                contentFrame.addView(view)
            }
            3 -> {
                val view = reposView ?: ReposView(
                    context = this,
                    tokenStore = tokenStore,
                    api = api
                ).also { reposView = it }
                contentFrame.addView(view)
            }
            2 -> {
                val auth = AuthView(
                    context = this,
                    tokenStore = tokenStore,
                    api = api,
                    onConnected = {
                        updateJobsBadge()
                        if (tokenStore.hasToken()) switchTab(0) else switchTab(2)
                    },
                    onThemeChange = {
                        recreate()
                    }
                )
                contentFrame.addView(auth)
            }
        }
    }

    private fun launchFilePicker(requestCode: Int) {
        if (!tokenStore.hasToken()) {
            Toast.makeText(this, "Önce Ayarlar sekmesinden GitHub token'ını ekle.", Toast.LENGTH_LONG).show()
            closeQuickBuildWithWater()
            switchTab(2)
            return
        }
        val openSystem = {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "*/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            startActivityForResult(intent, requestCode)
        }
        if (tokenStore.isUseCustomPicker()) {
            MorpheFilePickerDialog.show(
                context = this,
                allowMultiple = true,
                onFilesPicked = { picked ->
                    if (requestCode == REQ_QUICK_PICK_FILES) {
                        quickBuildView?.onFilesSelected(picked)
                    } else {
                        shipView?.addPickedFiles(picked)
                    }
                },
                onFallbackSystemPicker = { openSystem() }
            )
        } else {
            openSystem()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        if (requestCode != REQ_PICK_FILES && requestCode != REQ_QUICK_PICK_FILES) return

        val picked = mutableListOf<Pair<Uri, String>>()
        val clip = data.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i).uri
                picked.add(uri to queryDisplayName(uri))
            }
        } else {
            data.data?.let { uri ->
                picked.add(uri to queryDisplayName(uri))
            }
        }
        if (picked.isEmpty()) return

        if (requestCode == REQ_QUICK_PICK_FILES) {
            quickBuildView?.onFilesSelected(picked)
        } else {
            shipView?.addPickedFiles(picked)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        val qb = quickBuildView
        if (qb != null && qb.visibility == View.VISIBLE) {
            closeQuickBuildWithWater()
            return
        }
        if (activeTab != 0) {
            switchTab(0)
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastBackPressMs < 2000L) {
            super.onBackPressed()
        } else {
            lastBackPressMs = now
            Toast.makeText(this, "Çıkmak için tekrar geri bas.", Toast.LENGTH_SHORT).show()
        }
    }

    private fun queryDisplayName(uri: Uri): String {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) {
                    val name = c.getString(idx)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast("/") ?: "file.bin"
    }
}
