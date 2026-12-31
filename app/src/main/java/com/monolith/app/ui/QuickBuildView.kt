package com.monolith.app.ui

import android.content.Context
import android.net.Uri
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.monolith.app.core.BuildManager
import com.monolith.app.core.GitHubApi
import com.monolith.app.core.TokenStore
import com.monolith.app.util.ApkFileProvider

/**
 * Hızlı Derleme ekranı — paralel APK kuyruğu destekler.
 * Kullanıcı birden fazla APK'yı arka arkaya gönderebilir; ekrandan çıksa veya
 * uygulamayı arka plana alsa bile tüm derlemeler BuildManager üzerinden sürer.
 */
class QuickBuildView(
    context: Context,
    private val tokenStore: TokenStore,
    private val api: GitHubApi,
    private val onPickFiles: () -> Unit,
    private val onClose: () -> Unit
) : FrameLayout(context) {

    private var deleteAfterDone = true

    private val jobsContainer: LinearLayout
    private val emptyHint: TextView

    private val jobListener: () -> Unit = { renderJobs() }

    init {
        setBackgroundColor(MonoDesign.INK_PRIMARY)
        isClickable = true
        isFocusable = true

        val scroll = ScrollView(context).apply {
            isFillViewport = true
        }

        val sbId = resources.getIdentifier("status_bar_height", "dimen", "android")
        val sbHeight = if (sbId > 0) resources.getDimensionPixelSize(sbId) else 0

        val content = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                MonoDesign.dp(context, 20),
                sbHeight + MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 20),
                MonoDesign.dp(context, 32)
            )
        }

        // Üst sade bar
        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = "Hızlı Derleme"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 16f
                setTextColor(MonoDesign.SURFACE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "Kapat"
                typeface = MonoDesign.displayTypeface(false)
                textSize = 13f
                setTextColor(MonoDesign.SURFACE)
                background = MonoDesign.rounded(context, MonoDesign.INK_SOFT, radiusDp = 10)
                setPadding(MonoDesign.dp(context, 14), MonoDesign.dp(context, 7), MonoDesign.dp(context, 14), MonoDesign.dp(context, 7))
                setOnClickListener { onClose() }
            })
        }
        content.addView(topRow)

        // Kısa ve net başlık
        content.addView(TextView(context).apply {
            text = "Aynı anda birden\nfazla APK gönder."
            typeface = MonoDesign.displayTypeface(true)
            textSize = 27f
            setLineSpacing(MonoDesign.dp(context, 2).toFloat(), 1f)
            setTextColor(MonoDesign.SURFACE)
            setPadding(0, MonoDesign.dp(context, 20), 0, MonoDesign.dp(context, 6))
        })
        content.addView(TextView(context).apply {
            text = "Bu ekrandan çıksan da derlemeler arka planda sürer; sağ üstteki sayaçtan her zaman görebilirsin."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 13f
            setLineSpacing(MonoDesign.dp(context, 3).toFloat(), 1f)
            setTextColor(MonoDesign.ON_DARK_SUB)
            setPadding(0, 0, 0, MonoDesign.dp(context, 18))
        })

        // Her zaman geçici gizli repoda derler ve otomatik temizler
        content.addView(TextView(context).apply {
            text = "Hızlı APK Derle — her zaman geçici gizli bir repoda derlenir, APK hazır olunca repo otomatik silinir."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 12f
            setTextColor(MonoDesign.ON_DARK_SUB)
            background = MonoDesign.rounded(context, MonoDesign.INK_ELEVATED, radiusDp = 12, strokeColor = 0x33FFFFFF, strokeDp = 1)
            setPadding(MonoDesign.dp(context, 14), MonoDesign.dp(context, 11), MonoDesign.dp(context, 14), MonoDesign.dp(context, 11))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 14) }
        })

        // Ana dosya yükle butonu (her zaman aktif — paralel gönderim için)
        val uploadBtn = TextView(context).apply {
            text = "+ Dosya veya .zip Yükle"
            typeface = MonoDesign.displayTypeface(true)
            textSize = 15f
            gravity = Gravity.CENTER
            setTextColor(MonoDesign.INK_PRIMARY)
            background = MonoDesign.rounded(context, MonoDesign.SURFACE, radiusDp = 14)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                MonoDesign.dp(context, 54)
            ).apply { bottomMargin = MonoDesign.dp(context, 18) }
            MonoDesign.applyPressFeedback(this)
            setOnClickListener { onPickFiles() }
        }
        content.addView(uploadBtn)

        // Canlı kuyruk başlığı
        val queueHeader = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, MonoDesign.dp(context, 8))
            addView(TextView(context).apply {
                text = "Aktif ve Son Derlemeler"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 13.5f
                setTextColor(MonoDesign.SURFACE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "Temizle"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.ON_DARK_SUB)
                setOnClickListener { BuildManager.clearFinished() }
            })
        }
        content.addView(queueHeader)

        emptyHint = TextView(context).apply {
            text = "Henüz gönderilmiş bir derleme yok. Yukarıdaki düğmeyle ilk dosyanı ekleyebilirsin."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 12.5f
            setTextColor(MonoDesign.ON_DARK_SUB)
            setPadding(0, MonoDesign.dp(context, 6), 0, MonoDesign.dp(context, 6))
        }
        content.addView(emptyHint)

        jobsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        content.addView(jobsContainer)

        scroll.addView(content)
        addView(scroll)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        BuildManager.addListener(jobListener)
        renderJobs()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        BuildManager.removeListener(jobListener)
    }

    fun onFilesSelected(items: List<Pair<Uri, String>>) {
        if (items.isEmpty()) return
        if (!tokenStore.hasToken()) {
            emptyHint.visibility = View.VISIBLE
            emptyHint.text = "Önce Ayarlar sekmesinden GitHub token'ını ekle."
            return
        }
        BuildManager.enqueueBuild(
            context = context,
            tokenStore = tokenStore,
            api = api,
            pickedItems = items,
            deleteAfterDone = deleteAfterDone
        )
        renderJobs()
    }

    private fun renderJobs() {
        val list = BuildManager.getJobs()
        jobsContainer.removeAllViews()
        if (list.isEmpty()) {
            emptyHint.visibility = View.VISIBLE
            return
        }
        emptyHint.visibility = View.GONE

        list.forEach { job ->
            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                background = MonoDesign.rounded(context, MonoDesign.INK_ELEVATED, radiusDp = 14, strokeColor = 0x2EFFFFFF, strokeDp = 1)
                setPadding(MonoDesign.dp(context, 14), MonoDesign.dp(context, 12), MonoDesign.dp(context, 14), MonoDesign.dp(context, 12))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = MonoDesign.dp(context, 10) }

                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    addView(TextView(context).apply {
                        text = job.title
                        typeface = MonoDesign.displayTypeface(true)
                        textSize = 13.5f
                        setTextColor(MonoDesign.SURFACE)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    val statusColor = when (job.state) {
                        BuildManager.JobState.READY -> MonoDesign.STATUS_OK
                        BuildManager.JobState.FAILED -> MonoDesign.STATUS_ERR
                        BuildManager.JobState.RUNNING -> MonoDesign.ON_DARK_SUB
                    }
                    addView(TextView(context).apply {
                        text = job.stageText
                        typeface = MonoDesign.sansTypeface(false)
                        textSize = 11.5f
                        setTextColor(statusColor)
                    })
                }
                addView(row)

                if (job.state == BuildManager.JobState.RUNNING) {
                    addView(WaterProgressBar(context).apply {
                        setProgressFraction(job.progress)
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            MonoDesign.dp(context, 18)
                        ).apply { topMargin = MonoDesign.dp(context, 8) }
                    })
                }

                if (job.state == BuildManager.JobState.READY && job.apkFile != null) {
                    val actionsRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = MonoDesign.dp(context, 8) }

                        addView(TextView(context).apply {
                            text = "Kur"
                            typeface = MonoDesign.displayTypeface(true)
                            textSize = 12.5f
                            gravity = Gravity.CENTER
                            setTextColor(MonoDesign.INK_PRIMARY)
                            background = MonoDesign.rounded(context, MonoDesign.SURFACE, radiusDp = 10)
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 38), 1.2f).apply {
                                rightMargin = MonoDesign.dp(context, 6)
                            }
                            setOnClickListener {
                                job.apkFile?.let { file ->
                                    context.startActivity(ApkFileProvider.buildInstallIntent(context, file))
                                }
                            }
                        })
                        addView(TextView(context).apply {
                            text = "Kaydet"
                            typeface = MonoDesign.displayTypeface(true)
                            textSize = 12f
                            gravity = Gravity.CENTER
                            setTextColor(MonoDesign.SURFACE)
                            background = MonoDesign.rounded(context, if (MonoDesign.isColorMode) MonoDesign.ACCENT_STORAGE else MonoDesign.INK_SOFT, radiusDp = 10, strokeColor = 0x44FFFFFF, strokeDp = 1)
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 38), 1f).apply {
                                rightMargin = MonoDesign.dp(context, 6)
                            }
                            setOnClickListener {
                                val res = BuildManager.saveJobApk(context, job.id)
                                android.widget.Toast.makeText(
                                    context,
                                    if (res != null) "Kaydedildi: $res" else "Kaydedilemedi.",
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        })
                        addView(TextView(context).apply {
                            text = "Sil"
                            typeface = MonoDesign.displayTypeface(true)
                            textSize = 12f
                            gravity = Gravity.CENTER
                            setTextColor(MonoDesign.SURFACE)
                            background = MonoDesign.rounded(context, if (MonoDesign.isColorMode) MonoDesign.ACCENT_DELETE else MonoDesign.INK_SOFT, radiusDp = 10, strokeColor = 0x44FFFFFF, strokeDp = 1)
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 38), 0.8f)
                            setOnClickListener {
                                BuildManager.deleteJob(job.id)
                            }
                        })
                    }
                    addView(actionsRow)
                } else if (job.state == BuildManager.JobState.FAILED) {
                    val failRow = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { topMargin = MonoDesign.dp(context, 8) }

                        addView(TextView(context).apply {
                            text = "Hata Kaydı"
                            typeface = MonoDesign.displayTypeface(true)
                            textSize = 12f
                            gravity = Gravity.CENTER
                            setTextColor(MonoDesign.INK_PRIMARY)
                            background = MonoDesign.rounded(context, MonoDesign.SURFACE, radiusDp = 10)
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 36), 1.4f).apply {
                                rightMargin = MonoDesign.dp(context, 6)
                            }
                            setOnClickListener {
                                BuildManager.showErrorLogDialog(context, job)
                            }
                        })
                        addView(TextView(context).apply {
                            text = "Sil"
                            typeface = MonoDesign.displayTypeface(true)
                            textSize = 12f
                            gravity = Gravity.CENTER
                            setTextColor(MonoDesign.ON_DARK_SUB)
                            background = MonoDesign.rounded(context, MonoDesign.INK_SOFT, radiusDp = 10, strokeColor = 0x33FFFFFF, strokeDp = 1)
                            layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 36), 0.7f)
                            setOnClickListener {
                                BuildManager.deleteJob(job.id)
                            }
                        })
                    }
                    addView(failRow)
                }

                val lastLog = job.logs.lastOrNull()
                if (!lastLog.isNullOrBlank()) {
                    addView(TextView(context).apply {
                        text = lastLog
                        typeface = MonoDesign.monoTypeface(false)
                        textSize = 10f
                        setTextColor(MonoDesign.ON_DARK_SUB)
                        setPadding(0, MonoDesign.dp(context, 6), 0, 0)
                    })
                }
            }
            jobsContainer.addView(card)
        }
    }
}
