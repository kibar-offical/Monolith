package com.monolith.app.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.ViewGroup
import android.view.Window
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.monolith.app.core.YmlGenerator

/**
 * Otomatik GitHub Actions .yml dosyası oluşturma ve canlı düzenleme penceresi.
 */
object YmlBuilderDialog {

    fun show(
        context: Context,
        defaultName: String,
        defaultBranch: String,
        defaultDescription: String,
        initialContent: String?,
        onApply: (fileName: String, ymlContent: String) -> Unit
    ) {
        val dialog = Dialog(context)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)

        var selectedTemplate = YmlGenerator.Template.ANDROID_DEBUG

        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(MonoDesign.WHITE)
            background = MonoDesign.box(MonoDesign.WHITE, MonoDesign.BLACK, MonoDesign.dp(context, 2))
        }

        // Üst siyah başlık şeridi
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(MonoDesign.BLACK)
            setPadding(
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 16),
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 16)
            )
            addView(TextView(context).apply {
                text = "YML OLUŞTURUCU"
                typeface = MonoDesign.monoTypeface(true)
                textSize = 13f
                letterSpacing = 0.14f
                setTextColor(MonoDesign.WHITE)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            addView(TextView(context).apply {
                text = "X"
                typeface = MonoDesign.monoTypeface(true)
                textSize = 16f
                setTextColor(MonoDesign.WHITE)
                setPadding(MonoDesign.dp(context, 8), MonoDesign.dp(context, 2), MonoDesign.dp(context, 2), MonoDesign.dp(context, 2))
                setOnClickListener { dialog.dismiss() }
            })
        }
        root.addView(header)

        val scroll = ScrollView(context).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        val body = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 14),
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 18)
            )
        }

        val fileNameInput = MonoDesign.inputField(context, "build.yml", mono = true).apply {
            setText("monolith-release.yml")
        }
        val branchInput = MonoDesign.inputField(context, "main", mono = true).apply {
            setText(defaultBranch.ifBlank { "main" })
        }
        val javaInput = MonoDesign.inputField(context, "17", mono = true).apply {
            setText("17")
        }
        val tagInput = MonoDesign.inputField(context, "v1.0", mono = true).apply {
            setText("v1.0")
        }
        val globInput = MonoDesign.inputField(context, "app/build/outputs/apk/debug/*.apk", mono = true).apply {
            setText("app/build/outputs/apk/debug/*.apk")
        }
        val previewInput = MonoDesign.inputField(
            context,
            "YAML içeriği...",
            singleLine = false,
            mono = true,
            minLines = 11
        ).apply {
            textSize = 11f
        }

        fun regeneratePreview() {
            previewInput.setText(
                YmlGenerator.generate(
                    template = selectedTemplate,
                    workflowName = defaultName.ifBlank { "Monolith APK Build" },
                    branch = branchInput.text.toString(),
                    javaVersion = javaInput.text.toString(),
                    tagPrefix = tagInput.text.toString(),
                    releaseTitle = defaultName.ifBlank { "Release" },
                    releaseBody = defaultDescription,
                    apkGlob = globInput.text.toString()
                )
            )
        }

        // Şablon seçiciler
        body.addView(MonoDesign.sectionHeader(context, "01", "ŞABLON"))
        val templateButtons = mutableListOf<Pair<YmlGenerator.Template, TextView>>()
        YmlGenerator.Template.values().forEach { tpl ->
            val btn = TextView(context).apply {
                text = "${tpl.label}\n${tpl.subtitle}"
                typeface = MonoDesign.monoTypeface(false)
                textSize = 11f
                setPadding(
                    MonoDesign.dp(context, 12),
                    MonoDesign.dp(context, 10),
                    MonoDesign.dp(context, 12),
                    MonoDesign.dp(context, 10)
                )
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = MonoDesign.dp(context, 6) }
                setOnClickListener {
                    selectedTemplate = tpl
                    when (tpl) {
                        YmlGenerator.Template.ANDROID_DEBUG -> globInput.setText("app/build/outputs/apk/debug/*.apk")
                        YmlGenerator.Template.ANDROID_RELEASE -> globInput.setText("app/build/outputs/apk/release/*.apk")
                        YmlGenerator.Template.CUSTOM_RELEASE -> globInput.setText("**/*.apk")
                    }
                    templateButtons.forEach { (t, v) ->
                        val active = t == selectedTemplate
                        v.background = MonoDesign.box(
                            if (active) MonoDesign.BLACK else MonoDesign.PURE_WHITE,
                            MonoDesign.BLACK,
                            MonoDesign.dp(context, 1)
                        )
                        v.setTextColor(if (active) MonoDesign.WHITE else MonoDesign.BLACK)
                    }
                    regeneratePreview()
                }
            }
            templateButtons.add(tpl to btn)
            body.addView(btn)
        }
        // İlk seçimi uygula
        templateButtons.forEach { (t, v) ->
            val active = t == selectedTemplate
            v.background = MonoDesign.box(
                if (active) MonoDesign.BLACK else MonoDesign.PURE_WHITE,
                MonoDesign.BLACK,
                MonoDesign.dp(context, 1)
            )
            v.setTextColor(if (active) MonoDesign.WHITE else MonoDesign.BLACK)
        }

        body.addView(MonoDesign.sectionHeader(context, "02", "AYARLAR"))
        body.addView(label(context, "DOSYA ADI (.github/workflows/...)"))
        body.addView(fileNameInput, fieldLp(context))

        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = fieldLp(context)
        }
        val branchCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = MonoDesign.dp(context, 6)
            }
            addView(label(context, "BRANCH"))
            addView(branchInput)
        }
        val javaCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f).apply {
                rightMargin = MonoDesign.dp(context, 6)
            }
            addView(label(context, "JDK"))
            addView(javaInput)
        }
        val tagCol = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.8f)
            addView(label(context, "TAG ÖNEK"))
            addView(tagInput)
        }
        row.addView(branchCol)
        row.addView(javaCol)
        row.addView(tagCol)
        body.addView(row)

        body.addView(label(context, "APK ÇIKTI YOLU (GLOB)"))
        body.addView(globInput, fieldLp(context))

        val refreshBtn = MonoDesign.secondaryButton(context, "ÖNİZLEMEYİ YENİLE", 40).apply {
            setOnClickListener { regeneratePreview() }
        }
        body.addView(refreshBtn, fieldLp(context))

        body.addView(MonoDesign.sectionHeader(context, "03", "CANLI YAML"))
        body.addView(previewInput, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            MonoDesign.dp(context, 220)
        ))

        if (!initialContent.isNullOrBlank()) {
            previewInput.setText(initialContent)
        } else {
            regeneratePreview()
        }

        scroll.addView(body)
        root.addView(scroll)

        val footer = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 12),
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 16)
            )
            addView(MonoDesign.divider(context, MonoDesign.BLACK, 1))
            val saveBtn = MonoDesign.primaryButton(context, "YML DOSYASINI EKLE", 50).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    MonoDesign.dp(context, 50)
                ).apply { topMargin = MonoDesign.dp(context, 12) }
                setOnClickListener {
                    var fname = fileNameInput.text.toString().trim().ifBlank { "monolith-release.yml" }
                    if (!fname.endsWith(".yml") && !fname.endsWith(".yaml")) {
                        fname += ".yml"
                    }
                    onApply(fname, previewInput.text.toString())
                    dialog.dismiss()
                }
            }
            addView(saveBtn)
        }
        root.addView(footer)

        dialog.setContentView(root)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setLayout(
                (context.resources.displayMetrics.widthPixels * 0.94).toInt(),
                (context.resources.displayMetrics.heightPixels * 0.88).toInt()
            )
        }
        dialog.show()
    }

    private fun label(ctx: Context, text: String): TextView = TextView(ctx).apply {
        this.text = text
        typeface = MonoDesign.monoTypeface(false)
        textSize = 10f
        letterSpacing = 0.08f
        setTextColor(MonoDesign.GRAY_TEXT)
        setPadding(0, MonoDesign.dp(ctx, 4), 0, MonoDesign.dp(ctx, 4))
    }

    private fun fieldLp(ctx: Context): LinearLayout.LayoutParams {
        return LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = MonoDesign.dp(ctx, 10) }
    }
}
