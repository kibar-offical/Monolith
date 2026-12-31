package com.monolith.app.ui

import android.app.AlertDialog
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.Window
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.monolith.app.core.GitHubApi
import com.monolith.app.core.TokenStore
import com.monolith.app.model.RepoContentItem
import com.monolith.app.model.RepoInfo
import java.util.concurrent.Executors

/**
 * Repolarım sekmesi — GitHub'daki tüm açık ve gizli repoları listeler,
 * klasör/dosya içeriğini uygulama içinde gezdirir ve istenmeyen repoları siler.
 */
class ReposView(
    context: Context,
    private val tokenStore: TokenStore,
    private val api: GitHubApi
) : ScrollView(context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private var allRepos: List<RepoInfo> = emptyList()
    private var query = ""

    private val statusLabel: TextView
    private val listContainer: LinearLayout

    init {
        setBackgroundColor(MonoDesign.CANVAS)
        isFillViewport = true

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 96)
            )
        }

        val headerRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(context).apply {
                    text = "Repolarım"
                    typeface = MonoDesign.displayTypeface(true)
                    textSize = 24f
                    setTextColor(MonoDesign.INK_PRIMARY)
                })
                addView(TextView(context).apply {
                    text = "İçeriği gez, dosyaları oku, istemediklerini sil."
                    typeface = MonoDesign.sansTypeface(false)
                    textSize = 12.5f
                    setTextColor(MonoDesign.TEXT_MUTED)
                })
            })
            addView(MonoDesign.secondaryButton(context, "Yenile", 38).apply {
                layoutParams = LinearLayout.LayoutParams(MonoDesign.dp(context, 84), MonoDesign.dp(context, 38))
                setOnClickListener { loadRepos() }
            })
        }
        root.addView(headerRow)

        val searchInput = MonoDesign.inputField(context, "Repo ara...", singleLine = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = MonoDesign.dp(context, 12)
                bottomMargin = MonoDesign.dp(context, 8)
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s?.toString()?.trim().orEmpty()
                    renderList()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        root.addView(searchInput)

        statusLabel = TextView(context).apply {
            text = "Yükleniyor..."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 12f
            setTextColor(MonoDesign.TEXT_MUTED)
            setPadding(0, MonoDesign.dp(context, 4), 0, MonoDesign.dp(context, 10))
        }
        root.addView(statusLabel)

        listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        root.addView(listContainer)

        addView(root)
        loadRepos()
    }

    fun loadRepos() {
        if (!tokenStore.hasToken()) {
            statusLabel.text = "Önce Ayarlar sekmesinden GitHub token'ını ekle."
            listContainer.removeAllViews()
            return
        }
        statusLabel.text = "Repolar GitHub'dan getiriliyor..."
        executor.execute {
            val res = api.listRepos()
            mainHandler.post {
                if (res.ok && res.data != null) {
                    allRepos = res.data
                    statusLabel.text = "Toplam ${allRepos.size} repo bulundu."
                    renderList()
                } else {
                    statusLabel.text = "Hata: ${res.error ?: "Repolar alınamadı"}"
                }
            }
        }
    }

    private fun renderList() {
        listContainer.removeAllViews()
        val shown = allRepos.filter {
            query.isBlank() || it.name.contains(query, true) || it.fullName.contains(query, true)
        }
        if (shown.isEmpty()) {
            listContainer.addView(TextView(context).apply {
                text = if (allRepos.isEmpty()) "Gösterilecek repo yok." else "Aramayla eşleşen repo bulunamadı."
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12.5f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, MonoDesign.dp(context, 12), 0, 0)
            })
            return
        }

        shown.forEachIndexed { idx, repo ->
            val card = MonoDesign.card(context, paddingDp = 14).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = MonoDesign.dp(context, 10) }

                val top = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setOnClickListener { openRepoBrowser(repo, "") }
                    addView(TextView(context).apply {
                        text = repo.name
                        typeface = MonoDesign.displayTypeface(true)
                        textSize = 14.5f
                        setTextColor(MonoDesign.INK_PRIMARY)
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    })
                    addView(MonoDesign.badge(context, if (repo.isPrivate) "GİZLİ" else "AÇIK", inverted = repo.isPrivate))
                }
                addView(top)

                if (repo.description.isNotBlank()) {
                    addView(TextView(context).apply {
                        text = repo.description
                        typeface = MonoDesign.sansTypeface(false)
                        textSize = 12f
                        maxLines = 2
                        setTextColor(MonoDesign.TEXT_MUTED)
                        setPadding(0, MonoDesign.dp(context, 4), 0, 0)
                        setOnClickListener { openRepoBrowser(repo, "") }
                    })
                }

                val actions = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = MonoDesign.dp(context, 10) }

                    addView(MonoDesign.primaryButton(context, "İçerik", 36).apply {
                        layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 36), 1.15f).apply {
                            rightMargin = MonoDesign.dp(context, 6)
                        }
                        setOnClickListener { openRepoBrowser(repo, "") }
                    })

                    addView(MonoDesign.secondaryButton(context, "GitHub", 36).apply {
                        layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 36), 0.9f).apply {
                            rightMargin = MonoDesign.dp(context, 6)
                        }
                        setOnClickListener {
                            if (repo.htmlUrl.isNotBlank()) {
                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(repo.htmlUrl)))
                            }
                        }
                    })

                    addView(TextView(context).apply {
                        text = "Sil"
                        typeface = MonoDesign.displayTypeface(true)
                        textSize = 12.5f
                        gravity = Gravity.CENTER
                        setTextColor(MonoDesign.SURFACE)
                        val delColor = if (MonoDesign.isColorMode) MonoDesign.ACCENT_DELETE else MonoDesign.INK_PRIMARY
                        background = MonoDesign.rounded(context, delColor, radiusDp = 10)
                        layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 36), 0.7f)
                        MonoDesign.applyPressFeedback(this)
                        setOnClickListener { confirmDelete(repo) }
                    })
                }
                addView(actions)
            }

            if (tokenStore.isAnimationsEnabled()) {
                card.alpha = 0f
                card.translationY = MonoDesign.dp(context, 10).toFloat()
                card.animate()
                    .alpha(1f)
                    .translationY(0f)
                    .setStartDelay((idx * 30L).coerceAtMost(180L))
                    .setDuration(220L)
                    .start()
            }
            listContainer.addView(card)
        }
    }

    private fun openRepoBrowser(repo: RepoInfo, initialPath: String) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        var currentPath = initialPath

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.rounded(
                context,
                MonoDesign.SURFACE,
                radiusDp = 14,
                strokeColor = MonoDesign.INK_PRIMARY,
                strokeDp = 2
            )
            val p = MonoDesign.dp(context, 14)
            setPadding(p, p, p, p)
        }

        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(TextView(context).apply {
                text = repo.name
                typeface = MonoDesign.displayTypeface(true)
                textSize = 16f
                setTextColor(MonoDesign.INK_PRIMARY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "Secrets"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 11.5f
                setTextColor(MonoDesign.INK_PRIMARY)
                background = MonoDesign.rounded(context, MonoDesign.SURFACE_ALT, radiusDp = 8, strokeColor = MonoDesign.BORDER, strokeDp = 1)
                setPadding(MonoDesign.dp(context, 8), MonoDesign.dp(context, 4), MonoDesign.dp(context, 8), MonoDesign.dp(context, 4))
                setOnClickListener {
                    openAddSecretDialog(repo)
                }
            })
            addView(TextView(context).apply {
                text = "Kapat"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12.5f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(MonoDesign.dp(context, 10), MonoDesign.dp(context, 4), 0, MonoDesign.dp(context, 4))
                setOnClickListener { dialog.dismiss() }
            })
        }
        root.addView(header)

        val navRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, MonoDesign.dp(context, 8), 0, MonoDesign.dp(context, 8))
        }
        val backBtn = MonoDesign.secondaryButton(context, "Üst Klasör", 32).apply {
            textSize = 11.5f
            layoutParams = LinearLayout.LayoutParams(MonoDesign.dp(context, 88), MonoDesign.dp(context, 32)).apply {
                rightMargin = MonoDesign.dp(context, 8)
            }
            visibility = View.GONE
        }
        val pathLabel = TextView(context).apply {
            text = "/ (kök)"
            typeface = MonoDesign.monoTypeface(false)
            textSize = 11f
            setTextColor(MonoDesign.TEXT_MUTED)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        navRow.addView(backBtn)
        navRow.addView(pathLabel)
        root.addView(navRow)

        val itemsScroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.56f).toInt()
            )
        }
        val itemsContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        itemsScroll.addView(itemsContainer)
        root.addView(itemsScroll)

        fun loadDir(path: String) {
            currentPath = path.trim('/')
            pathLabel.text = if (currentPath.isBlank()) "/ (kök)" else "/$currentPath"
            backBtn.visibility = if (currentPath.isBlank()) View.GONE else View.VISIBLE
            itemsContainer.removeAllViews()
            itemsContainer.addView(TextView(context).apply {
                text = "Yükleniyor..."
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, MonoDesign.dp(context, 12), 0, MonoDesign.dp(context, 12))
            })

            executor.execute {
                val res = api.listRepoContents(repo.fullName, currentPath)
                mainHandler.post {
                    itemsContainer.removeAllViews()
                    if (!res.ok || res.data == null) {
                        itemsContainer.addView(TextView(context).apply {
                            text = "Hata: ${res.error ?: "İçerik alınamadı"}"
                            typeface = MonoDesign.sansTypeface(false)
                            textSize = 12f
                            setTextColor(MonoDesign.STATUS_ERR)
                            setPadding(0, MonoDesign.dp(context, 12), 0, 0)
                        })
                        return@post
                    }
                    if (res.data.isEmpty()) {
                        itemsContainer.addView(TextView(context).apply {
                            text = "Bu klasör boş."
                            typeface = MonoDesign.sansTypeface(false)
                            textSize = 12f
                            setTextColor(MonoDesign.TEXT_MUTED)
                            setPadding(0, MonoDesign.dp(context, 12), 0, 0)
                        })
                        return@post
                    }
                    res.data.forEach { item ->
                        val row = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                            background = MonoDesign.rounded(
                                context,
                                MonoDesign.SURFACE_ALT,
                                radiusDp = 8,
                                strokeColor = MonoDesign.BORDER,
                                strokeDp = 1
                            )
                            setPadding(
                                MonoDesign.dp(context, 10),
                                MonoDesign.dp(context, 9),
                                MonoDesign.dp(context, 10),
                                MonoDesign.dp(context, 9)
                            )
                            layoutParams = LinearLayout.LayoutParams(
                                LinearLayout.LayoutParams.MATCH_PARENT,
                                LinearLayout.LayoutParams.WRAP_CONTENT
                            ).apply { bottomMargin = MonoDesign.dp(context, 6) }

                            val iconKind = when {
                                item.type == "dir" -> MonoIcons.Kind.FOLDER
                                item.name.endsWith(".apk", true) -> MonoIcons.Kind.APK
                                item.name.endsWith(".zip", true) -> MonoIcons.Kind.ZIP
                                item.name.endsWith(".yml", true) || item.name.endsWith(".yaml", true) -> MonoIcons.Kind.YML
                                else -> MonoIcons.Kind.FILE
                            }
                            addView(MonoIcons.view(context, iconKind, MonoDesign.INK_PRIMARY, 20).apply {
                                layoutParams = LinearLayout.LayoutParams(
                                    MonoDesign.dp(context, 20),
                                    MonoDesign.dp(context, 20)
                                ).apply { rightMargin = MonoDesign.dp(context, 10) }
                            })

                            addView(LinearLayout(context).apply {
                                orientation = LinearLayout.VERTICAL
                                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                addView(TextView(context).apply {
                                    text = item.name
                                    typeface = MonoDesign.displayTypeface(item.type == "dir")
                                    textSize = 13f
                                    setTextColor(MonoDesign.INK_PRIMARY)
                                })
                                if (item.type != "dir" && item.size > 0) {
                                    addView(TextView(context).apply {
                                        text = MonoDesign.formatBytes(item.size)
                                        typeface = MonoDesign.sansTypeface(false)
                                        textSize = 10.5f
                                        setTextColor(MonoDesign.TEXT_MUTED)
                                    })
                                }
                            })

                            addView(TextView(context).apply {
                                text = if (item.type == "dir") "Aç" else "Oku"
                                typeface = MonoDesign.displayTypeface(true)
                                textSize = 11f
                                setTextColor(MonoDesign.TEXT_MUTED)
                            })

                            setOnClickListener {
                                if (item.type == "dir") {
                                    loadDir(item.path)
                                } else {
                                    openFileViewer(repo, item)
                                }
                            }
                        }
                        itemsContainer.addView(row)
                    }
                }
            }
        }

        backBtn.setOnClickListener {
            val parent = currentPath.substringBeforeLast("/", "")
            loadDir(parent)
        }

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.94).toInt(),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
        loadDir(initialPath)
    }

    private fun openFileViewer(repo: RepoInfo, item: RepoContentItem) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.rounded(
                context,
                MonoDesign.SURFACE,
                radiusDp = 14,
                strokeColor = MonoDesign.INK_PRIMARY,
                strokeDp = 2
            )
            val p = MonoDesign.dp(context, 14)
            setPadding(p, p, p, p)
        }

        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, MonoDesign.dp(context, 8))
            addView(TextView(context).apply {
                text = item.name
                typeface = MonoDesign.displayTypeface(true)
                textSize = 14.5f
                setTextColor(MonoDesign.INK_PRIMARY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "Kapat"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12.5f
                setTextColor(MonoDesign.TEXT_MUTED)
                setOnClickListener { dialog.dismiss() }
            })
        })

        val codeView = TextView(context).apply {
            text = "Dosya yükleniyor..."
            typeface = MonoDesign.monoTypeface(false)
            textSize = 10.5f
            setTextColor(MonoDesign.SURFACE)
            setTextIsSelectable(true)
        }

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                (context.resources.displayMetrics.heightPixels * 0.50f).toInt()
            ).apply { bottomMargin = MonoDesign.dp(context, 10) }
            background = MonoDesign.rounded(context, MonoDesign.INK_PRIMARY, radiusDp = 10, strokeColor = MonoDesign.BORDER, strokeDp = 1)
            val sp = MonoDesign.dp(context, 10)
            setPadding(sp, sp, sp, sp)
            addView(codeView)
        }
        root.addView(scroll)

        var loadedText = ""
        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(MonoDesign.primaryButton(context, "Kopyala", 38).apply {
                layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 38), 1f).apply {
                    rightMargin = MonoDesign.dp(context, 6)
                }
                setOnClickListener {
                    if (loadedText.isNotBlank()) {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText(item.name, loadedText))
                        Toast.makeText(context, "Kopyalandı.", Toast.LENGTH_SHORT).show()
                    }
                }
            })
            addView(MonoDesign.secondaryButton(context, "GitHub", 38).apply {
                layoutParams = LinearLayout.LayoutParams(0, MonoDesign.dp(context, 38), 1f)
                setOnClickListener {
                    if (item.htmlUrl.isNotBlank()) {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(item.htmlUrl)))
                    }
                }
            })
        })

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.94).toInt(),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()

        executor.execute {
            val res = api.readRepoFileText(repo.fullName, item.path)
            mainHandler.post {
                if (res.ok && res.data != null) {
                    loadedText = res.data
                    codeView.text = res.data
                } else {
                    codeView.text = res.error ?: "Dosya okunamadı."
                }
            }
        }
    }


    private fun openAddSecretDialog(repo: RepoInfo) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.rounded(
                context,
                MonoDesign.SURFACE,
                radiusDp = 14,
                strokeColor = MonoDesign.INK_PRIMARY,
                strokeDp = 2
            )
            val p = MonoDesign.dp(context, 16)
            setPadding(p, p, p, p)
        }

        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, MonoDesign.dp(context, 8))
            addView(TextView(context).apply {
                text = "Actions Secret Ekle"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 15.5f
                setTextColor(MonoDesign.INK_PRIMARY)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "Kapat"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12.5f
                setTextColor(MonoDesign.TEXT_MUTED)
                setOnClickListener { dialog.dismiss() }
            })
        })

        val nameInput = MonoDesign.inputField(context, "Secret adı (ör. KEYSTORE_PASSWORD)", singleLine = true).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 8) }
        }
        val valueInput = MonoDesign.inputField(context, "Değer (şifrelenerek GitHub'a gönderilir)", singleLine = false).apply {
            minLines = 3
            maxLines = 6
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 8) }
        }
        val statusTv = TextView(context).apply {
            text = "LibSodium (crypto_box_seal) ile cihazda şifrelenip doğrudan depoya yazılır."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 11.5f
            setTextColor(MonoDesign.TEXT_MUTED)
            setPadding(0, 0, 0, MonoDesign.dp(context, 10))
        }

        // Hızlı isim kısayolları
        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 8) }
            listOf("KEYSTORE_BASE64", "KEYSTORE_PASSWORD", "KEY_ALIAS").forEachIndexed { idx, preset ->
                addView(TextView(context).apply {
                    text = preset.replace("KEYSTORE_", "KS_").replace("PASSWORD", "PASS")
                    typeface = MonoDesign.displayTypeface(true)
                    textSize = 10f
                    gravity = Gravity.CENTER
                    setTextColor(MonoDesign.INK_PRIMARY)
                    background = MonoDesign.rounded(context, MonoDesign.SURFACE_ALT, radiusDp = 8, strokeColor = MonoDesign.BORDER, strokeDp = 1)
                    setPadding(MonoDesign.dp(context, 6), MonoDesign.dp(context, 6), MonoDesign.dp(context, 6), MonoDesign.dp(context, 6))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < 2) rightMargin = MonoDesign.dp(context, 5)
                    }
                    setOnClickListener { nameInput.setText(preset) }
                })
            }
        }

        val saveBtn = MonoDesign.primaryButton(context, "Şifrele ve Gönder", 42).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                MonoDesign.dp(context, 42)
            ).apply { bottomMargin = MonoDesign.dp(context, 8) }
        }
        saveBtn.setOnClickListener {
            val sName = nameInput.text.toString().trim()
            val sVal = valueInput.text.toString()
            if (sName.isBlank() || sVal.isBlank()) {
                statusTv.text = "Secret adı ve değeri gerekli."
                return@setOnClickListener
            }
            saveBtn.isEnabled = false
            saveBtn.text = "Gönderiliyor..."
            statusTv.text = "Açık anahtar alınıyor ve LibSodium ile şifreleniyor..."
            executor.execute {
                val res = api.setRepoSecret(repo.fullName, sName, sVal)
                mainHandler.post {
                    saveBtn.isEnabled = true
                    saveBtn.text = "Şifrele ve Gönder"
                    if (res.ok) {
                        statusTv.text = "Kaydedildi: ${sName.uppercase()}"
                        statusTv.setTextColor(MonoDesign.STATUS_OK)
                        Toast.makeText(context, "Secret kaydedildi: ${sName.uppercase()}", Toast.LENGTH_SHORT).show()
                        valueInput.setText("")
                    } else {
                        statusTv.text = "Hata: ${res.error}"
                        statusTv.setTextColor(MonoDesign.STATUS_ERR)
                    }
                }
            }
        }

        val webBtn = MonoDesign.secondaryButton(context, "GitHub Secrets Sayfasını Aç", 36).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                MonoDesign.dp(context, 36)
            )
            setOnClickListener {
                val url = "https://github.com/${repo.fullName}/settings/secrets/actions"
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        }

        root.addView(quickRow)
        root.addView(nameInput)
        root.addView(valueInput)
        root.addView(statusTv)
        root.addView(saveBtn)
        root.addView(webBtn)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.92).toInt(),
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        dialog.show()
    }

    private fun confirmDelete(repo: RepoInfo) {
        AlertDialog.Builder(context)
            .setTitle("Repoyu sil")
            .setMessage("'${repo.fullName}' reposunu GitHub'dan kalıcı olarak silmek istediğine emin misin?")
            .setPositiveButton("Sil") { _, _ ->
                deleteRepo(repo)
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun deleteRepo(repo: RepoInfo) {
        statusLabel.text = "Siliniyor: ${repo.fullName}..."
        executor.execute {
            val res = api.deleteRepo(repo.fullName)
            mainHandler.post {
                if (res.ok) {
                    tokenStore.removeTrackedRepo(repo.fullName)
                    allRepos = allRepos.filterNot { it.fullName.equals(repo.fullName, true) }
                    statusLabel.text = "Silindi: ${repo.fullName} (Kalan: ${allRepos.size})"
                    Toast.makeText(context, "Silindi: ${repo.name}", Toast.LENGTH_SHORT).show()
                    renderList()
                } else {
                    statusLabel.text = "Silinemedi: ${res.error}"
                    Toast.makeText(context, "Hata: ${res.error}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}
