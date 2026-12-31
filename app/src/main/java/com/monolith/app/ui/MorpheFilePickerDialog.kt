package com.monolith.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Dahili dosya seçici — Morphe Manager (https://github.com/MorpheApp/morphe-manager, GPL-3.0)
 * dosya gezgini tasarımından ilham alınarak Monolith için sıfır bağımlılıkla yazılmıştır.
 *
 * Özellikler:
 * - Tıklanabilir yol çubuğu (Breadcrumb)
 * - Hızlı klasör kısayolları (Dahili Depolama / Download / Documents)
 * - Canlı arama filtresi
 * - Sıralama (Ad A-Z / Z-A / Boyut / Tarih) + Gizli dosya gösterme
 * - Çoklu dosya seçimi + sistem seçicisi yedeği
 */
object MorpheFilePickerDialog {

    private enum class SortMode(val label: String) {
        NAME_ASC("A-Z"),
        NAME_DESC("Z-A"),
        SIZE_DESC("Boyut"),
        DATE_DESC("Yeni")
    }

    fun show(
        context: Context,
        allowMultiple: Boolean = true,
        onFilesPicked: (List<Pair<Uri, String>>) -> Unit,
        onFallbackSystemPicker: () -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        val storageRoot = Environment.getExternalStorageDirectory()
        val downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)

        var currentDir: File = if (downloadDir != null && downloadDir.exists() && downloadDir.canRead()) {
            downloadDir
        } else {
            storageRoot
        }
        var sortMode = SortMode.DATE_DESC
        var showHidden = false
        var query = ""
        val selectedFiles = linkedSetOf<File>()

        val dateFmt = SimpleDateFormat("dd.MM.yy HH:mm", Locale.getDefault())

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            background = MonoDesign.rounded(context, MonoDesign.SURFACE, radiusDp = 20, strokeColor = MonoDesign.BORDER, strokeDp = 1)
            setPadding(0, 0, 0, MonoDesign.dp(context, 12))
        }

        // Üst başlık
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(MonoDesign.INK_PRIMARY)
            setPadding(MonoDesign.dp(context, 16), MonoDesign.dp(context, 14), MonoDesign.dp(context, 16), MonoDesign.dp(context, 14))
            addView(TextView(context).apply {
                text = "Dosya Seçici"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 15.5f
                setTextColor(MonoDesign.SURFACE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "Kapat"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 13f
                setTextColor(MonoDesign.ON_DARK_SUB)
                setOnClickListener { dialog.dismiss() }
            })
        }
        root.addView(header)

        // Hızlı klasör + arama + sıralama araç çubuğu
        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(MonoDesign.dp(context, 14), MonoDesign.dp(context, 10), MonoDesign.dp(context, 14), MonoDesign.dp(context, 8))
        }

        val breadcrumbScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        val breadcrumbRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        breadcrumbScroll.addView(breadcrumbRow)
        controls.addView(breadcrumbScroll)

        val quickRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, MonoDesign.dp(context, 8), 0, MonoDesign.dp(context, 8))
        }
        val sortBtn = TextView(context)
        val hiddenBtn = TextView(context)
        val confirmBtn = MonoDesign.primaryButton(context, "Seçilenleri Ekle", 44)
        val listContainer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 4), MonoDesign.dp(context, 12), MonoDesign.dp(context, 10))
        }

        fun updateConfirmButton() {
            confirmBtn.text = if (selectedFiles.isEmpty()) {
                "Dosya seç veya sistem seçicisini kullan"
            } else {
                "Seçilenleri Ekle (${selectedFiles.size})"
            }
            confirmBtn.alpha = if (selectedFiles.isEmpty()) 0.55f else 1f
        }

        lateinit var renderDir: () -> Unit

        fun renderBreadcrumbs() {
            breadcrumbRow.removeAllViews()
            val chain = mutableListOf<File>()
            var p: File? = currentDir
            while (p != null) {
                chain.add(0, p)
                if (p.absolutePath == storageRoot.absolutePath) break
                p = p.parentFile
            }
            chain.forEachIndexed { idx, dir ->
                val label = if (dir.absolutePath == storageRoot.absolutePath) "Dahili Depolama" else dir.name
                breadcrumbRow.addView(TextView(context).apply {
                    text = if (idx < chain.size - 1) "$label   " else label
                    typeface = MonoDesign.displayTypeface(idx == chain.size - 1)
                    textSize = 12f
                    setTextColor(if (idx == chain.size - 1) MonoDesign.INK_PRIMARY else MonoDesign.TEXT_MUTED)
                    setOnClickListener {
                        currentDir = dir
                        renderDir()
                    }
                })
            }
        }

        fun chip(label: String, onClick: () -> Unit): TextView {
            return TextView(context).apply {
                text = label
                typeface = MonoDesign.displayTypeface(false)
                textSize = 11f
                setTextColor(MonoDesign.INK_PRIMARY)
                background = MonoDesign.rounded(context, MonoDesign.SURFACE_ALT, radiusDp = 10, strokeColor = MonoDesign.BORDER, strokeDp = 1)
                setPadding(MonoDesign.dp(context, 10), MonoDesign.dp(context, 6), MonoDesign.dp(context, 10), MonoDesign.dp(context, 6))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { rightMargin = MonoDesign.dp(context, 6) }
                setOnClickListener { onClick() }
            }
        }

        quickRow.addView(chip("Download") {
            if (downloadDir != null && downloadDir.exists()) {
                currentDir = downloadDir
                renderDir()
            }
        })
        quickRow.addView(chip("Documents") {
            if (docsDir != null && docsDir.exists()) {
                currentDir = docsDir
                renderDir()
            }
        })
        quickRow.addView(chip("Kök") {
            currentDir = storageRoot
            renderDir()
        })

        sortBtn.apply {
            typeface = MonoDesign.displayTypeface(true)
            textSize = 11f
            setTextColor(MonoDesign.INK_PRIMARY)
            background = MonoDesign.rounded(context, MonoDesign.SURFACE_ALT, radiusDp = 10, strokeColor = MonoDesign.BORDER, strokeDp = 1)
            setPadding(MonoDesign.dp(context, 10), MonoDesign.dp(context, 6), MonoDesign.dp(context, 10), MonoDesign.dp(context, 6))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { rightMargin = MonoDesign.dp(context, 6) }
            setOnClickListener {
                val values = SortMode.values()
                sortMode = values[(sortMode.ordinal + 1) % values.size]
                text = "Sıra: ${sortMode.label}"
                renderDir()
            }
        }
        sortBtn.text = "Sıra: ${sortMode.label}"
        quickRow.addView(sortBtn)

        hiddenBtn.apply {
            text = "Gizli"
            typeface = MonoDesign.displayTypeface(true)
            textSize = 11f
            setTextColor(MonoDesign.TEXT_MUTED)
            background = MonoDesign.rounded(context, MonoDesign.SURFACE_ALT, radiusDp = 10, strokeColor = MonoDesign.BORDER, strokeDp = 1)
            setPadding(MonoDesign.dp(context, 10), MonoDesign.dp(context, 6), MonoDesign.dp(context, 10), MonoDesign.dp(context, 6))
            setOnClickListener {
                showHidden = !showHidden
                setTextColor(if (showHidden) MonoDesign.SURFACE else MonoDesign.TEXT_MUTED)
                background = MonoDesign.rounded(
                    context,
                    if (showHidden) MonoDesign.INK_PRIMARY else MonoDesign.SURFACE_ALT,
                    radiusDp = 10,
                    strokeColor = MonoDesign.BORDER,
                    strokeDp = 1
                )
                renderDir()
            }
        }
        quickRow.addView(hiddenBtn)
        val quickScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            addView(quickRow)
        }
        controls.addView(quickScroll)

        val searchInput = MonoDesign.inputField(context, "Klasörde ara...", singleLine = true).apply {
            textSize = 13f
            setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 9), MonoDesign.dp(context, 12), MonoDesign.dp(context, 9))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    query = s?.toString()?.trim().orEmpty()
                    renderDir()
                }
                override fun afterTextChanged(s: Editable?) {}
            })
        }
        controls.addView(searchInput)
        root.addView(controls)
        root.addView(MonoDesign.divider(context, MonoDesign.BORDER, 1))

        renderDir = {
            renderBreadcrumbs()
            listContainer.removeAllViews()

            val rawEntries = try {
                currentDir.listFiles()?.toList().orEmpty()
            } catch (_: Exception) {
                emptyList()
            }

            val filtered = rawEntries
                .filter { showHidden || !it.name.startsWith(".") }
                .filter { query.isBlank() || it.name.contains(query, ignoreCase = true) }

            val dirs = filtered.filter { it.isDirectory }
            val files = filtered.filter { it.isFile }

            val sortedDirs = when (sortMode) {
                SortMode.NAME_DESC -> dirs.sortedByDescending { it.name.lowercase() }
                SortMode.DATE_DESC -> dirs.sortedByDescending { it.lastModified() }
                else -> dirs.sortedBy { it.name.lowercase() }
            }
            val sortedFiles = when (sortMode) {
                SortMode.NAME_ASC -> files.sortedBy { it.name.lowercase() }
                SortMode.NAME_DESC -> files.sortedByDescending { it.name.lowercase() }
                SortMode.SIZE_DESC -> files.sortedByDescending { it.length() }
                SortMode.DATE_DESC -> files.sortedByDescending { it.lastModified() }
            }

            val allItems = sortedDirs + sortedFiles
            if (allItems.isEmpty()) {
                listContainer.addView(TextView(context).apply {
                    text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                        "Android 11+ dosya erişim izni kapalı olduğu için sadece klasörler görünüyor. İzin verip tekrar açabilirsin."
                    } else {
                        "Bu klasörde gösterilecek dosya yok."
                    }
                    typeface = MonoDesign.sansTypeface(false)
                    textSize = 12.5f
                    setTextColor(MonoDesign.TEXT_MUTED)
                    setPadding(MonoDesign.dp(context, 8), MonoDesign.dp(context, 20), MonoDesign.dp(context, 8), MonoDesign.dp(context, 20))
                })
            }

            allItems.forEach { file ->
                val isSelected = selectedFiles.contains(file)
                val row = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    background = MonoDesign.rounded(
                        context,
                        if (isSelected) MonoDesign.INK_PRIMARY else MonoDesign.SURFACE,
                        radiusDp = 12,
                        strokeColor = if (isSelected) MonoDesign.INK_PRIMARY else MonoDesign.BORDER,
                        strokeDp = 1
                    )
                    setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 10), MonoDesign.dp(context, 12), MonoDesign.dp(context, 10))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = MonoDesign.dp(context, 6) }

                    val iconKind = when {
                        file.isDirectory -> MonoIcons.Kind.FOLDER
                        file.name.endsWith(".zip", true) -> MonoIcons.Kind.ZIP
                        file.name.endsWith(".apk", true) -> MonoIcons.Kind.APK
                        file.name.endsWith(".yml", true) || file.name.endsWith(".yaml", true) -> MonoIcons.Kind.YML
                        else -> MonoIcons.Kind.FILE
                    }
                    val iconColor = if (isSelected) MonoDesign.SURFACE else MonoDesign.INK_PRIMARY
                    val iconWrap = LinearLayout(context).apply {
                        setPadding(0, 0, MonoDesign.dp(context, 10), 0)
                        gravity = Gravity.CENTER
                        addView(MonoIcons.view(context, iconKind, iconColor, 20))
                    }
                    addView(iconWrap)

                    addView(LinearLayout(context).apply {
                        orientation = LinearLayout.VERTICAL
                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                        addView(TextView(context).apply {
                            text = file.name
                            typeface = MonoDesign.displayTypeface(file.isDirectory || isSelected)
                            textSize = 13f
                            maxLines = 1
                            setTextColor(if (isSelected) MonoDesign.SURFACE else MonoDesign.INK_PRIMARY)
                        })
                        val meta = if (file.isDirectory) {
                            "Klasör · ${dateFmt.format(Date(file.lastModified()))}"
                        } else {
                            "${MonoDesign.formatBytes(file.length())} · ${dateFmt.format(Date(file.lastModified()))}"
                        }
                        addView(TextView(context).apply {
                            text = meta
                            typeface = MonoDesign.sansTypeface(false)
                            textSize = 11f
                            setTextColor(if (isSelected) MonoDesign.ON_DARK_SUB else MonoDesign.TEXT_MUTED)
                        })
                    })

                    if (isSelected) {
                        addView(TextView(context).apply {
                            text = "OK"
                            typeface = MonoDesign.displayTypeface(true)
                            textSize = 14f
                            setTextColor(MonoDesign.SURFACE)
                        })
                    }

                    setOnClickListener {
                        if (file.isDirectory) {
                            currentDir = file
                            renderDir()
                        } else if (allowMultiple) {
                            if (selectedFiles.contains(file)) {
                                selectedFiles.remove(file)
                            } else {
                                selectedFiles.add(file)
                            }
                            updateConfirmButton()
                            renderDir()
                        } else {
                            onFilesPicked(listOf(Uri.fromFile(file) to file.name))
                            dialog.dismiss()
                        }
                    }
                }
                listContainer.addView(row)
            }
            updateConfirmButton()
        }

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
            addView(listContainer)
        }
        root.addView(scroll)

        // Alt aksiyonlar
        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(MonoDesign.dp(context, 14), MonoDesign.dp(context, 8), MonoDesign.dp(context, 14), 0)
            addView(confirmBtn.apply {
                setOnClickListener {
                    if (selectedFiles.isNotEmpty()) {
                        onFilesPicked(selectedFiles.map { Uri.fromFile(it) to it.name })
                        dialog.dismiss()
                    }
                }
            })
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
                addView(MonoDesign.primaryButton(context, "Tüm Dosyalara İzin Ver", 42).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        MonoDesign.dp(context, 42)
                    ).apply { topMargin = MonoDesign.dp(context, 8) }
                    setOnClickListener {
                        try {
                            val permIntent = Intent(
                                Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            context.startActivity(permIntent)
                        } catch (_: Exception) {
                            context.startActivity(Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION))
                        }
                        dialog.dismiss()
                    }
                })
            }
            addView(MonoDesign.secondaryButton(context, "Sistem Dosya Seçicisini Aç", 40).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    MonoDesign.dp(context, 40)
                ).apply { topMargin = MonoDesign.dp(context, 8) }
                setOnClickListener {
                    dialog.dismiss()
                    onFallbackSystemPicker()
                }
            })
        }
        root.addView(footer)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.94).toInt(),
                (context.resources.displayMetrics.heightPixels * 0.84).toInt()
            )
        }
        renderDir()
        dialog.show()
    }
}
