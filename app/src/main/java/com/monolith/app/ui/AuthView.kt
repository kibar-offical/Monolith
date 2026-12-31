package com.monolith.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.monolith.app.core.GitHubApi
import com.monolith.app.core.TokenStore
import java.util.concurrent.Executors

/**
 * Hesap & GitHub Token ekranı — sade, anlaşılır ve yönlendirici.
 */
class AuthView(
    context: Context,
    private val tokenStore: TokenStore,
    private val api: GitHubApi,
    private val onConnected: () -> Unit,
    private val onThemeChange: (isColor: Boolean) -> Unit = {}
) : FrameLayout(context) {

    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()

    private val statusText: TextView
    private val tokenInput = MonoDesign.inputField(
        context,
        "ghp_... kodunu buraya yapıştır",
        singleLine = true,
        password = true,
        mono = true
    )

    init {
        setBackgroundColor(MonoDesign.CANVAS)

        addView(MonoDesign.SoftDotBackground(context), LayoutParams(
            LayoutParams.MATCH_PARENT,
            LayoutParams.MATCH_PARENT
        ))

        val scroll = ScrollView(context).apply {
            isFillViewport = true
        }

        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 18),
                MonoDesign.dp(context, 28)
            )
        }

        // Başlık
        container.addView(TextView(context).apply {
            text = "GitHub Bağlantısı"
            typeface = MonoDesign.displayTypeface(true)
            textSize = 26f
            setTextColor(MonoDesign.INK_PRIMARY)
        })
        container.addView(TextView(context).apply {
            text = "Token'ını bir kez eklemen yeterli. Sonrasında her şey tek dokunuşla çalışır."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 13.5f
            setLineSpacing(MonoDesign.dp(context, 3).toFloat(), 1f)
            setTextColor(MonoDesign.TEXT_MUTED)
            setPadding(0, MonoDesign.dp(context, 4), 0, MonoDesign.dp(context, 18))
        })

        // Tema seçici (Siyah-Beyaz / Renkli)
        val themeCard = MonoDesign.card(context, paddingDp = 16).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 14) }

            addView(TextView(context).apply {
                text = "Tema"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 14f
                setTextColor(MonoDesign.INK_PRIMARY)
                setPadding(0, 0, 0, MonoDesign.dp(context, 8))
            })
            addView(MonoDesign.BinarySwitch(
                context = context,
                leftLabel = "Siyah-Beyaz",
                rightLabel = "Renkli",
                initialLeftSelected = !tokenStore.isColorTheme(),
                accentColor = MonoDesign.ACCENT_THEME
            ) { isMono ->
                tokenStore.setColorTheme(!isMono)
                MonoDesign.applyTheme(!isMono, tokenStore.isSharpCorners())
                onThemeChange(!isMono)
            })
            addView(TextView(context).apply {
                text = "Animasyonlar"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, MonoDesign.dp(context, 12), 0, MonoDesign.dp(context, 5))
            })
            addView(MonoDesign.BinarySwitch(
                context = context,
                leftLabel = "Açık",
                rightLabel = "Kapalı",
                initialLeftSelected = tokenStore.isAnimationsEnabled(),
                accentColor = MonoDesign.ACCENT_CORNER
            ) { animOn ->
                tokenStore.setAnimationsEnabled(animOn)
                MonoDesign.animationsEnabled = animOn
            })
            addView(TextView(context).apply {
                text = "Köşe görünümü"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, MonoDesign.dp(context, 12), 0, MonoDesign.dp(context, 5))
            })
            addView(MonoDesign.BinarySwitch(
                context = context,
                leftLabel = "Keskin",
                rightLabel = "Normal",
                initialLeftSelected = tokenStore.isSharpCorners(),
                accentColor = MonoDesign.ACCENT_CORNER
            ) { sharp ->
                tokenStore.setSharpCorners(sharp)
                MonoDesign.applyTheme(tokenStore.isColorTheme(), sharp)
                onThemeChange(tokenStore.isColorTheme())
            })
        }
        container.addView(themeCard)

        // İndirme, Kurulum ve Dosya Seçici tercihleri
        val prefsCard = MonoDesign.card(context, paddingDp = 16).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 14) }

            addView(TextView(context).apply {
                text = "Kurulum ve Dosya Ayarları"
                typeface = MonoDesign.displayTypeface(true)
                textSize = 14f
                setTextColor(MonoDesign.INK_PRIMARY)
                setPadding(0, 0, 0, MonoDesign.dp(context, 10))
            })

            addView(TextView(context).apply {
                text = "APK hazır olunca kurulum ekranını otomatik aç"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, 0, 0, MonoDesign.dp(context, 5))
            })
            addView(MonoDesign.BinarySwitch(
                context = context,
                leftLabel = "Otomatik aç",
                rightLabel = "Beklet (Yükle)",
                initialLeftSelected = tokenStore.isAutoInstall(),
                accentColor = MonoDesign.ACCENT_INSTALL
            ) { auto ->
                tokenStore.setAutoInstall(auto)
            })

            addView(TextView(context).apply {
                text = "İndirilen APK'yı ana dizinde /Monolith klasörüne kaydet"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, MonoDesign.dp(context, 12), 0, MonoDesign.dp(context, 5))
            })
            addView(MonoDesign.BinarySwitch(
                context = context,
                leftLabel = "Evet, kaydet",
                rightLabel = "Kaydetme",
                initialLeftSelected = tokenStore.isSaveToStorage(),
                accentColor = MonoDesign.ACCENT_STORAGE
            ) { save ->
                tokenStore.setSaveToStorage(save)
            })

            addView(TextView(context).apply {
                text = "Dahili Dosya Seçici (Morphe Manager tarzı)"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, MonoDesign.dp(context, 12), 0, MonoDesign.dp(context, 5))
            })
            addView(MonoDesign.BinarySwitch(
                context = context,
                leftLabel = "Dahili seçici",
                rightLabel = "Sistem seçici",
                initialLeftSelected = tokenStore.isUseCustomPicker(),
                accentColor = MonoDesign.ACCENT_PICKER
            ) { custom ->
                tokenStore.setUseCustomPicker(custom)
            })
            addView(TextView(context).apply {
                text = "Obtainium (APK'lar) sekmesini göster"
                typeface = MonoDesign.sansTypeface(false)
                textSize = 12f
                setTextColor(MonoDesign.TEXT_MUTED)
                setPadding(0, MonoDesign.dp(context, 12), 0, MonoDesign.dp(context, 5))
            })
            addView(MonoDesign.BinarySwitch(
                context = context,
                leftLabel = "Açık",
                rightLabel = "Kapalı",
                initialLeftSelected = tokenStore.isShowReleasesTab(),
                accentColor = MonoDesign.ACCENT_OBTAINIUM
            ) { show ->
                tokenStore.setShowReleasesTab(show)
                onThemeChange(tokenStore.isColorTheme())
            })
            addView(TextView(context).apply {
                text = "Dahili dosya gezgini Morphe Manager (GPL-3.0) tasarımından ilham alınmıştır."
                typeface = MonoDesign.sansTypeface(false)
                textSize = 10.5f
                setTextColor(MonoDesign.TEXT_HINT)
                setPadding(0, MonoDesign.dp(context, 8), 0, 0)
            })
        }
        container.addView(prefsCard)

        // Sınırsız kayıtlı GitHub hesapları listesi
        val savedAccounts = tokenStore.getAccountUsernames()
        val activeUser = tokenStore.getUsername()
        if (savedAccounts.isNotEmpty()) {
            val accountsCard = MonoDesign.card(context, fill = MonoDesign.INK_PRIMARY, border = MonoDesign.INK_PRIMARY, paddingDp = 16).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = MonoDesign.dp(context, 14) }

                addView(TextView(context).apply {
                    text = "Kayıtlı Hesaplar (${savedAccounts.size})"
                    typeface = MonoDesign.displayTypeface(true)
                    textSize = 13.5f
                    setTextColor(MonoDesign.SURFACE)
                    setPadding(0, 0, 0, MonoDesign.dp(context, 10))
                })

                savedAccounts.forEach { user ->
                    val isActive = user.equals(activeUser, ignoreCase = true)
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        background = MonoDesign.rounded(
                            context,
                            if (isActive) MonoDesign.SURFACE else MonoDesign.INK_ELEVATED,
                            radiusDp = 10,
                            strokeColor = if (isActive) MonoDesign.SURFACE else 0x44FFFFFF,
                            strokeDp = 1
                        )
                        setPadding(MonoDesign.dp(context, 12), MonoDesign.dp(context, 10), MonoDesign.dp(context, 10), MonoDesign.dp(context, 10))
                        layoutParams = LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            LinearLayout.LayoutParams.WRAP_CONTENT
                        ).apply { bottomMargin = MonoDesign.dp(context, 7) }

                        addView(TextView(context).apply {
                            text = if (isActive) "@$user (Aktif)" else "@$user"
                            typeface = MonoDesign.displayTypeface(isActive)
                            textSize = 13f
                            setTextColor(if (isActive) MonoDesign.INK_PRIMARY else MonoDesign.SURFACE)
                            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                            setOnClickListener {
                                tokenStore.setActiveAccount(user)
                                onThemeChange(tokenStore.isColorTheme())
                            }
                        })
                        if (!isActive) {
                            addView(TextView(context).apply {
                                text = "Seç"
                                typeface = MonoDesign.displayTypeface(true)
                                textSize = 11.5f
                                setTextColor(MonoDesign.SURFACE)
                                setPadding(MonoDesign.dp(context, 10), MonoDesign.dp(context, 4), MonoDesign.dp(context, 10), MonoDesign.dp(context, 4))
                                setOnClickListener {
                                    tokenStore.setActiveAccount(user)
                                    onThemeChange(tokenStore.isColorTheme())
                                }
                            })
                        }
                        addView(TextView(context).apply {
                            text = "Sil"
                            typeface = MonoDesign.displayTypeface(true)
                            textSize = 11.5f
                            setTextColor(if (isActive) MonoDesign.INK_PRIMARY else MonoDesign.ON_DARK_SUB)
                            setPadding(MonoDesign.dp(context, 8), MonoDesign.dp(context, 4), MonoDesign.dp(context, 4), MonoDesign.dp(context, 4))
                            setOnClickListener {
                                tokenStore.removeAccount(user)
                                onThemeChange(tokenStore.isColorTheme())
                            }
                        })
                    }
                    addView(row)
                }
            }
            container.addView(accountsCard)
        }

        // Token giriş kartı
        val vaultCard = MonoDesign.card(context, paddingDp = 16).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = MonoDesign.dp(context, 14) }
        }

        vaultCard.addView(TextView(context).apply {
            text = "Yeni Hesap / Token Ekle"
            typeface = MonoDesign.displayTypeface(true)
            textSize = 14f
            setTextColor(MonoDesign.INK_PRIMARY)
            setPadding(0, 0, 0, MonoDesign.dp(context, 8))
        })
        vaultCard.addView(tokenInput)

        vaultCard.addView(TextView(context).apply {
            text = "Tam erişimli (full-scope) GitHub token'ın da doğrudan çalışır. Token sadece bu cihazda şifreli (Android Keystore) saklanır."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 11.5f
            setTextColor(MonoDesign.TEXT_MUTED)
            setPadding(0, MonoDesign.dp(context, 8), 0, MonoDesign.dp(context, 14))
        })

        statusText = TextView(context).apply {
            typeface = MonoDesign.sansTypeface(false)
            textSize = 12.5f
            setTextColor(MonoDesign.INK_PRIMARY)
            visibility = View.GONE
            setPadding(0, 0, 0, MonoDesign.dp(context, 10))
        }
        vaultCard.addView(statusText)

        vaultCard.addView(MonoDesign.primaryButton(context, "Doğrula ve Bağlan", 48).apply {
            setOnClickListener { verifyAndSave() }
        })

        if (tokenStore.hasToken()) {
            vaultCard.addView(MonoDesign.secondaryButton(context, "Token'ı Kaldır", 42).apply {
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    MonoDesign.dp(context, 42)
                ).apply { topMargin = MonoDesign.dp(context, 10) }
                setOnClickListener {
                    tokenStore.clearToken()
                    showStatus("Token cihazdan kaldırıldı.")
                    onConnected()
                }
            })
        }
        container.addView(vaultCard)

        // Token alma rehberi kartı (nokta atışı direkt GitHub URL)
        val helpCard = MonoDesign.card(context, fill = MonoDesign.SURFACE, border = MonoDesign.BORDER, paddingDp = 16)
        helpCard.addView(TextView(context).apply {
            text = "Token'ın yok mu?"
            typeface = MonoDesign.displayTypeface(true)
            textSize = 14.5f
            setTextColor(MonoDesign.INK_PRIMARY)
            setPadding(0, 0, 0, MonoDesign.dp(context, 6))
        })
        helpCard.addView(TextView(context).apply {
            text = "1. Aşağıdaki düğmeyle GitHub sayfasını aç.\n" +
                "2. 'repo', 'workflow' ve 'delete_repo' kutuları hazır seçili gelir.\n" +
                "3. Süreyi seçip 'Generate token'a bas, çıkan kodu kopyalayıp yukarı yapıştır."
            typeface = MonoDesign.sansTypeface(false)
            textSize = 12.5f
            setLineSpacing(MonoDesign.dp(context, 4).toFloat(), 1f)
            setTextColor(MonoDesign.TEXT_MUTED)
            setPadding(0, 0, 0, MonoDesign.dp(context, 12))
        })
        helpCard.addView(MonoDesign.secondaryButton(context, "GitHub Token Sayfasını Aç", 46).apply {
            setOnClickListener {
                val directUrl = "https://github.com/settings/tokens/new?description=Monolith%20Android&scopes=repo,workflow,delete_repo"
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(directUrl)))
            }
        })
        container.addView(helpCard)

        scroll.addView(container)
        addView(scroll)
    }

    private fun verifyAndSave() {
        val tk = tokenInput.text.toString().trim()
        if (tk.isEmpty()) {
            showStatus("Lütfen GitHub token'ını yapıştır.", MonoDesign.STATUS_ERR)
            return
        }
        showStatus("GitHub ile doğrulanıyor...", MonoDesign.TEXT_MUTED)
        executor.execute {
            val res = api.getUser(overrideToken = tk)
            mainHandler.post {
                if (res.ok && res.data != null) {
                    tokenStore.saveToken(tk, res.data.login)
                    tokenInput.setText("")
                    showStatus("Bağlandı: @${res.data.login}", MonoDesign.STATUS_OK)
                    onConnected()
                } else {
                    showStatus("Hata: ${res.error ?: "Token doğrulanamadı"}", MonoDesign.STATUS_ERR)
                }
            }
        }
    }

    private fun showStatus(msg: String, color: Int = MonoDesign.INK_PRIMARY) {
        statusText.visibility = View.VISIBLE
        statusText.setTextColor(color)
        statusText.text = msg
    }
}
