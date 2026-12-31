package com.monolith.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/**
 * Emoji veya hazır görsel kullanmadan, saf Canvas ile çizilmiş geometrik ikonlar.
 */
object MonoIcons {

    enum class Kind {
        FOLDER,
        ZIP,
        APK,
        YML,
        FILE
    }

    fun view(context: Context, kind: Kind, color: Int, sizeDp: Int = 20): View {
        val px = MonoDesign.dp(context, sizeDp)
        return IconView(context, kind, color).apply {
            layoutParams = android.widget.LinearLayout.LayoutParams(px, px)
        }
    }

    private class IconView(
        context: Context,
        private val kind: Kind,
        color: Int
    ) : View(context) {

        private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeWidth = MonoDesign.dp(context, 1).toFloat().coerceAtLeast(2.4f)
            strokeJoin = Paint.Join.MITER
            strokeCap = Paint.Cap.SQUARE
        }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.FILL
        }
        private val path = Path()

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val p = w * 0.14f
            path.reset()

            when (kind) {
                Kind.FOLDER -> {
                    path.moveTo(p, h * 0.25f)
                    path.lineTo(w * 0.42f, h * 0.25f)
                    path.lineTo(w * 0.52f, h * 0.36f)
                    path.lineTo(w - p, h * 0.36f)
                    path.lineTo(w - p, h - p)
                    path.lineTo(p, h - p)
                    path.close()
                    canvas.drawPath(path, stroke)
                }

                Kind.ZIP -> {
                    canvas.drawRect(p, p, w - p, h - p, stroke)
                    // Fermuar diş çizgileri
                    val cx = w / 2f
                    canvas.drawLine(cx - w * 0.08f, h * 0.28f, cx + w * 0.08f, h * 0.28f, stroke)
                    canvas.drawLine(cx - w * 0.08f, h * 0.44f, cx + w * 0.08f, h * 0.44f, stroke)
                    canvas.drawRect(cx - w * 0.1f, h * 0.58f, cx + w * 0.1f, h * 0.74f, fill)
                }

                Kind.APK -> {
                    // Altıgen / kutu + indirme oku
                    canvas.drawRect(p, p * 1.4f, w - p, h - p, stroke)
                    val cx = w / 2f
                    canvas.drawLine(cx, h * 0.30f, cx, h * 0.66f, stroke)
                    path.moveTo(cx - w * 0.18f, h * 0.52f)
                    path.lineTo(cx, h * 0.70f)
                    path.lineTo(cx + w * 0.18f, h * 0.52f)
                    canvas.drawPath(path, stroke)
                }

                Kind.YML -> {
                    // Yapılandırma / kod çizgileri
                    canvas.drawRect(p, p, w - p, h - p, stroke)
                    canvas.drawLine(w * 0.28f, h * 0.34f, w * 0.72f, h * 0.34f, stroke)
                    canvas.drawLine(w * 0.38f, h * 0.52f, w * 0.72f, h * 0.52f, stroke)
                    canvas.drawLine(w * 0.38f, h * 0.70f, w * 0.60f, h * 0.70f, stroke)
                }

                Kind.FILE -> {
                    // Katlı köşe belge ikonu
                    path.moveTo(p * 1.2f, p)
                    path.lineTo(w * 0.66f, p)
                    path.lineTo(w - p * 1.2f, h * 0.34f)
                    path.lineTo(w - p * 1.2f, h - p)
                    path.lineTo(p * 1.2f, h - p)
                    path.close()
                    canvas.drawPath(path, stroke)
                    canvas.drawLine(w * 0.66f, p, w * 0.66f, h * 0.34f, stroke)
                    canvas.drawLine(w * 0.66f, h * 0.34f, w - p * 1.2f, h * 0.34f, stroke)
                }
            }
        }
    }
}
