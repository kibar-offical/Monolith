package com.monolith.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.InputType
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * MONOLITH — Modern Siyah-Beyaz / Gri Tonlamalı Tasarım Sistemi.
 * Yumuşak katmanlar, net hiyerarşi, yüksek okunabilirlik ve sade durum renkleri.
 */
object MonoDesign {

    var isColorMode: Boolean = false
        private set
    var isSharpMode: Boolean = true
        private set
    var animationsEnabled: Boolean = true

    // Renkli modda her anahtarın kendi sakin vurgusu
    const val ACCENT_THEME = 0xFF3730A3.toInt()
    const val ACCENT_CORNER = 0xFF334155.toInt()
    const val ACCENT_INSTALL = 0xFF15803D.toInt()
    const val ACCENT_STORAGE = 0xFF0369A1.toInt()
    const val ACCENT_PICKER = 0xFFB45309.toInt()
    const val ACCENT_OBTAINIUM = 0xFF0F766E.toInt()
    const val ACCENT_DELETE = 0xFFB91C1C.toInt()

    // Açık tema yüzeyleri (varsayılan: siyah-beyaz / gri tonları)
    var CANVAS = 0xFFF6F6F6.toInt() // Saf siyah-beyaz kağıt
    var SURFACE = 0xFFFFFFFF.toInt()
    var SURFACE_ALT = 0xFFEDEDED.toInt()
    var BORDER = 0xFFD4D4D4.toInt()
    var BORDER_STRONG = 0xFF111111.toInt()

    // Koyu tema / ana aksan yüzeyleri
    var INK_PRIMARY = 0xFF141416.toInt()
    var INK_ELEVATED = 0xFF1F1F23.toInt()
    var INK_SOFT = 0xFF2B2B30.toInt()
    var TEXT_MUTED = 0xFF63636B.toInt()
    var TEXT_HINT = 0xFF8E8E96.toInt()
    var ON_DARK_SUB = 0xFFA7A7B0.toInt()
    var WAVE_BACK = 0xAA3A3A40.toInt()
    var WAVE_FRONT = 0xFF141416.toInt()

    // Durum vurguları
    const val STATUS_OK = 0xFF16A34A.toInt()
    const val STATUS_WARN = 0xFFD97706.toInt()
    const val STATUS_ERR = 0xFFDC2626.toInt()

    // Geriye uyumluluk takma adları
    val BLACK: Int get() = INK_PRIMARY
    val INK: Int get() = INK_ELEVATED
    val WHITE: Int get() = CANVAS
    val PURE_WHITE: Int get() = SURFACE
    val PAPER_ALT: Int get() = SURFACE_ALT
    val GRAY_TEXT: Int get() = TEXT_MUTED
    val HAIRLINE: Int get() = BORDER

    fun applyTheme(colorTheme: Boolean, sharpCorners: Boolean = isSharpMode) {
        isSharpMode = sharpCorners
        isColorMode = colorTheme
        if (colorTheme) {
            // Zarif okyanus mavisi / arduvaz tema
            CANVAS = 0xFFF2F6FA.toInt()
            SURFACE = 0xFFFFFFFF.toInt()
            SURFACE_ALT = 0xFFE6EEF6.toInt()
            BORDER = 0xFFD3DFEB.toInt()
            BORDER_STRONG = 0xFFB0C4D8.toInt()
            INK_PRIMARY = 0xFF0F3D6E.toInt()
            INK_ELEVATED = 0xFF16324F.toInt()
            INK_SOFT = 0xFF204870.toInt()
            TEXT_MUTED = 0xFF475569.toInt()
            TEXT_HINT = 0xFF7B8FA6.toInt()
            ON_DARK_SUB = 0xFFB8CBE0.toInt()
            WAVE_BACK = 0xAA0284C7.toInt()
            WAVE_FRONT = 0xFF0F3D6E.toInt()
        } else {
            // Modern siyah-beyaz / gri tonlamalı tema
            CANVAS = 0xFFF6F6F6.toInt() // Saf siyah-beyaz kağıt
            SURFACE = 0xFFFFFFFF.toInt()
            SURFACE_ALT = 0xFFEDEDED.toInt()
            BORDER = 0xFFD4D4D4.toInt()
            BORDER_STRONG = 0xFF111111.toInt()
            INK_PRIMARY = 0xFF0A0A0A.toInt()
            INK_ELEVATED = 0xFF181818.toInt()
            INK_SOFT = 0xFF2C2C2C.toInt()
            TEXT_MUTED = 0xFF525252.toInt()
            TEXT_HINT = 0xFF8A8A8A.toInt()
            ON_DARK_SUB = 0xFFBFBFBF.toInt()
            WAVE_BACK = 0xAA4A4A4A.toInt()
            WAVE_FRONT = 0xFF0A0A0A.toInt()
        }
    }

    fun dp(ctx: Context, value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics
        ).toInt()
    }

    fun rounded(
        ctx: Context,
        fillColor: Int,
        radiusDp: Int = 14,
        strokeColor: Int = Color.TRANSPARENT,
        strokeDp: Int = 0
    ): android.graphics.drawable.Drawable {
        val r = if (isSharpMode) 0f else dp(ctx, radiusDp).toFloat()
        val s = if (strokeDp > 0) dp(ctx, strokeDp).toFloat().coerceAtLeast(1.6f) else 0f
        return FountainPenDrawable(
            fillColor = fillColor,
            inkColor = if (strokeDp > 0) strokeColor else fillColor,
            strokePx = s,
            cornerRadiusPx = r,
            withShadow = strokeDp > 0 && !isSharpMode
        )
    }

    fun box(fillColor: Int, strokeColor: Int = Color.TRANSPARENT, strokePx: Int = 0, radiusPx: Float = 24f): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            setColor(fillColor)
            cornerRadius = if (isSharpMode) 0f else radiusPx
            if (strokePx > 0) setStroke(strokePx, strokeColor)
        }
    }

    fun displayTypeface(bold: Boolean = true): Typeface {
        return Typeface.create("sans-serif-black", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun monoTypeface(bold: Boolean = false): Typeface {
        return Typeface.create(Typeface.MONOSPACE, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun sansTypeface(bold: Boolean = false): Typeface {
        return Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    fun applyPressFeedback(view: View) {
        view.setOnTouchListener { v, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    if (animationsEnabled) v.animate().alpha(0.88f).scaleX(0.982f).scaleY(0.982f).setDuration(75).start()
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (animationsEnabled) v.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(120).start()
                }
            }
            false
        }
    }

    fun divider(ctx: Context, color: Int = BORDER, heightDp: Int = 1): View {
        return View(ctx).apply {
            setBackgroundColor(color)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(ctx, heightDp)
            )
        }
    }

    fun card(ctx: Context, fill: Int = SURFACE, border: Int = BORDER, paddingDp: Int = 16): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(ctx, fill, radiusDp = 16, strokeColor = border, strokeDp = 1)
            setPadding(dp(ctx, paddingDp), dp(ctx, paddingDp), dp(ctx, paddingDp), dp(ctx, paddingDp))
        }
    }

    fun sectionTitle(ctx: Context, title: String, subtitle: String = ""): LinearLayout {
        return LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 2), dp(ctx, 16), dp(ctx, 2), dp(ctx, 8))

            addView(TextView(ctx).apply {
                text = title
                typeface = displayTypeface(true)
                textSize = 15.5f
                setTextColor(INK_PRIMARY)
            })
            if (subtitle.isNotBlank()) {
                addView(TextView(ctx).apply {
                    text = subtitle
                    typeface = sansTypeface(false)
                    textSize = 12.5f
                    setTextColor(TEXT_MUTED)
                    setPadding(0, dp(ctx, 2), 0, 0)
                })
            }
        }
    }

    fun sectionHeader(ctx: Context, index: String, title: String, rightTag: String = ""): LinearLayout {
        return sectionTitle(ctx, title, rightTag)
    }

    fun inputField(
        ctx: Context,
        hintText: String,
        singleLine: Boolean = true,
        password: Boolean = false,
        mono: Boolean = false,
        minLines: Int = 1
    ): EditText {
        return EditText(ctx).apply {
            hint = hintText
            setHintTextColor(TEXT_HINT)
            setTextColor(INK_PRIMARY)
            textSize = if (mono) 13f else 14f
            typeface = if (mono) monoTypeface(false) else sansTypeface(false)
            background = rounded(ctx, SURFACE_ALT, radiusDp = 12, strokeColor = BORDER, strokeDp = 1)
            setPadding(dp(ctx, 14), dp(ctx, 13), dp(ctx, 14), dp(ctx, 13))
            isSingleLine = singleLine
            if (!singleLine) {
                this.minLines = minLines
                gravity = Gravity.TOP or Gravity.START
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            } else if (password) {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            } else {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            }
        }
    }

    fun primaryButton(ctx: Context, label: String, heightDp: Int = 50): TextView {
        return TextView(ctx).apply {
            text = label
            typeface = displayTypeface(true)
            textSize = 14f
            gravity = Gravity.CENTER
            setTextColor(SURFACE)
            background = rounded(ctx, INK_PRIMARY, radiusDp = 13)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(ctx, heightDp)
            )
            isClickable = true
            isFocusable = true
            applyPressFeedback(this)
        }
    }

    fun secondaryButton(ctx: Context, label: String, heightDp: Int = 46): TextView {
        return TextView(ctx).apply {
            text = label
            typeface = displayTypeface(false)
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(INK_PRIMARY)
            background = rounded(ctx, SURFACE, radiusDp = 12, strokeColor = BORDER_STRONG, strokeDp = 1)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(ctx, heightDp)
            )
            isClickable = true
            isFocusable = true
            applyPressFeedback(this)
        }
    }

    fun badge(ctx: Context, label: String, inverted: Boolean = false): TextView {
        return TextView(ctx).apply {
            text = label
            typeface = displayTypeface(true)
            textSize = 10.5f
            setTextColor(if (inverted) SURFACE else INK_PRIMARY)
            background = rounded(
                ctx,
                if (inverted) INK_PRIMARY else SURFACE_ALT,
                radiusDp = 8,
                strokeColor = if (inverted) INK_PRIMARY else BORDER,
                strokeDp = 1
            )
            setPadding(dp(ctx, 8), dp(ctx, 4), dp(ctx, 8), dp(ctx, 4))
        }
    }

    /**
     * Açık veya koyu yüzeyde net şekilde anlaşılabilen yumuşak yuvarlak ikili seçici.
     */
    class BinarySwitch(
        context: Context,
        leftLabel: String,
        rightLabel: String,
        initialLeftSelected: Boolean = true,
        private val darkSurface: Boolean = false,
        private val accentColor: Int? = null,
        private val onChange: (isLeftSelected: Boolean) -> Unit
    ) : LinearLayout(context) {

        private var leftSelected = initialLeftSelected
        private val leftBtn = TextView(context)
        private val rightBtn = TextView(context)

        init {
            orientation = HORIZONTAL
            val pad = dp(context, 4)
            setPadding(pad, pad, pad, pad)
            background = if (darkSurface) {
                rounded(context, 0xFF0E0E10.toInt(), radiusDp = 12, strokeColor = 0xFF3A3A40.toInt(), strokeDp = 1)
            } else {
                rounded(context, SURFACE_ALT, radiusDp = 12, strokeColor = BORDER, strokeDp = 1)
            }

            val lp = LayoutParams(0, dp(context, 38), 1f)
            leftBtn.apply {
                text = leftLabel
                typeface = displayTypeface(true)
                textSize = 12.5f
                gravity = Gravity.CENTER
                layoutParams = lp
                setOnClickListener { setLeftSelected(true, notify = true) }
            }
            rightBtn.apply {
                text = rightLabel
                typeface = displayTypeface(true)
                textSize = 12.5f
                gravity = Gravity.CENTER
                layoutParams = LayoutParams(0, dp(context, 38), 1f)
                setOnClickListener { setLeftSelected(false, notify = true) }
            }
            addView(leftBtn)
            addView(rightBtn)
            render()
        }

        fun setLeftSelected(value: Boolean, notify: Boolean = false) {
            if (leftSelected == value && !notify) return
            leftSelected = value
            render()
            if (notify) onChange(leftSelected)
        }

        fun isLeftSelected(): Boolean = leftSelected

        private fun render() {
            val activeBg = if (isColorMode && accentColor != null) accentColor else if (darkSurface) SURFACE else INK_PRIMARY
            val activeFg = if (isColorMode && accentColor != null) SURFACE else if (darkSurface) INK_PRIMARY else SURFACE
            val inactiveFg = if (darkSurface) ON_DARK_SUB else TEXT_MUTED

            leftBtn.background = if (leftSelected) rounded(context, activeBg, 9) else null
            leftBtn.setTextColor(if (leftSelected) activeFg else inactiveFg)
            rightBtn.background = if (!leftSelected) rounded(context, activeBg, 9) else null
            rightBtn.setTextColor(if (!leftSelected) activeFg else inactiveFg)
        }
    }

    /**
     * Yumuşak gri noktalı arka plan dokusu (Ayarlar/Token ekranı için).
     */
    class SoftDotBackground(context: Context) : View(context) {
        private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x16141416
            style = Paint.Style.FILL
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val step = dp(context, 28).toFloat()
            val r = dp(context, 1).toFloat().coerceAtLeast(1.5f)
            var x = step / 2f
            while (x < width) {
                var y = step / 2f
                while (y < height) {
                    canvas.drawCircle(x, y, r, dotPaint)
                    y += step
                }
                x += step
            }
        }
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0) return "—"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format("%.1f MB", mb)
        } else {
            String.format("%.0f KB", kb)
        }
    }
}
