package com.monolith.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.view.View
import kotlin.math.sin

/**
 * El çizimi dolma kalem (fountain pen) kenarlık ve kart arka planı.
 * Keskin modda (0dp) mürekkep kalemle çizilmiş hafif organik çift çizgi,
 * Normal modda ise yumuşak yuvarlak defter/eskiz sayfası çerçevesi çizer.
 */
class FountainPenDrawable(
    private val fillColor: Int,
    private val inkColor: Int,
    private val strokePx: Float,
    private val cornerRadiusPx: Float,
    private val withShadow: Boolean = false
) : Drawable() {

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = fillColor
        style = Paint.Style.FILL
    }
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x18000000
        style = Paint.Style.FILL
    }
    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = inkColor
        style = Paint.Style.STROKE
        strokeWidth = strokePx.coerceAtLeast(1.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val sketchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = (inkColor and 0x00FFFFFF) or 0x33000000
        style = Paint.Style.STROKE
        strokeWidth = (strokePx * 0.55f).coerceAtLeast(1f)
        strokeCap = Paint.Cap.ROUND
    }
    private val path = Path()
    private val rect = RectF()

    override fun draw(canvas: Canvas) {
        val b: Rect = bounds
        val inset = strokePx + if (withShadow) 4f else 1f
        val left = b.left + inset
        val top = b.top + inset
        val right = b.right - inset - if (withShadow) 3f else 0f
        val bottom = b.bottom - inset - if (withShadow) 4f else 0f
        if (right <= left || bottom <= top) return

        rect.set(left, top, right, bottom)

        if (cornerRadiusPx > 2f) {
            // Normal / yumuşak eskiz defteri modu
            if (withShadow) {
                canvas.drawRoundRect(
                    left + 3f, top + 4f, right + 3f, bottom + 4f,
                    cornerRadiusPx, cornerRadiusPx, shadowPaint
                )
            }
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, fillPaint)
            if (strokePx > 0f) {
                canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, inkPaint)
                // İkinci hafif el çizimi kontur
                val inset2 = 2.5f
                if (right - left > 24f && bottom - top > 24f) {
                    canvas.drawRoundRect(
                        left + inset2, top + inset2, right - inset2, bottom - inset2,
                        (cornerRadiusPx - 2f).coerceAtLeast(4f),
                        (cornerRadiusPx - 2f).coerceAtLeast(4f),
                        sketchPaint
                    )
                }
            }
        } else {
            // Keskin dolma kalem modu
            if (withShadow) {
                canvas.drawRect(left + 3f, top + 4f, right + 3f, bottom + 4f, shadowPaint)
            }
            canvas.drawRect(rect, fillPaint)
            if (strokePx > 0f) {
                // Hafif organik el titremeli kenar çizgisi
                path.reset()
                val wobble = 1.4f
                val segs = 6
                path.moveTo(left, top)
                for (i in 1..segs) {
                    val t = i.toFloat() / segs
                    path.lineTo(left + (right - left) * t, top + sin(i * 1.9).toFloat() * wobble)
                }
                for (i in 1..segs) {
                    val t = i.toFloat() / segs
                    path.lineTo(right + sin(i * 2.3).toFloat() * wobble, top + (bottom - top) * t)
                }
                for (i in segs downTo 0) {
                    val t = i.toFloat() / segs
                    path.lineTo(left + (right - left) * t, bottom + sin(i * 2.1).toFloat() * wobble)
                }
                for (i in segs downTo 0) {
                    val t = i.toFloat() / segs
                    path.lineTo(left + sin(i * 1.7).toFloat() * wobble, top + (bottom - top) * t)
                }
                path.close()
                canvas.drawPath(path, inkPaint)

                // Köşe dolma kalem taşma çizgileri (mimari/eskiz hissi)
                val tick = 5.5f
                canvas.drawLine(left - tick, top, left + tick, top, sketchPaint)
                canvas.drawLine(left, top - tick, left, top + tick, sketchPaint)
                canvas.drawLine(right - tick, bottom, right + tick, bottom, sketchPaint)
                canvas.drawLine(right, bottom - tick, right, bottom + tick, sketchPaint)
            }
        }
    }

    override fun setAlpha(alpha: Int) {
        fillPaint.alpha = alpha
        inkPaint.alpha = alpha
        sketchPaint.alpha = (alpha * 0.25f).toInt()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        fillPaint.colorFilter = colorFilter
        inkPaint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

/**
 * Arka plana zarif dolma kalem çizgileri, köşe taramaları ve hafif defter dokusu ekler.
 * Sayfanın boş ve monoton görünmesini engeller.
 */
class FountainPenBackdropView(context: Context) : View(context) {

    private val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x0B0A0A0A
        strokeWidth = 1.2f
    }
    private val hatchPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x100A0A0A
        strokeWidth = 1.5f
        strokeCap = Paint.Cap.ROUND
    }
    private val nibPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x120A0A0A
        style = Paint.Style.STROKE
        strokeWidth = 2f
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        // Sol kenarda ince defter marj çizgisi
        val marginX = MonoDesign.dp(context, 14).toFloat()
        canvas.drawLine(marginX, 0f, marginX, h, rulePaint)

        // Hafif yatay defter çizgileri
        val lineStep = MonoDesign.dp(context, 38).toFloat()
        var y = lineStep
        while (y < h) {
            canvas.drawLine(0f, y, w, y, rulePaint)
            y += lineStep
        }

        // Sağ üst köşe el çizimi çapraz tarama süsü
        val step = MonoDesign.dp(context, 12).toFloat()
        for (i in 0..8) {
            val offset = i * step
            canvas.drawLine(w - offset, 0f, w, offset, hatchPaint)
        }

        // Sol alt köşe el çizimi çapraz tarama süsü
        for (i in 0..7) {
            val offset = i * step
            canvas.drawLine(0f, h - offset, offset, h, hatchPaint)
        }

        // Sağ alt köşeye doğru zarif dolma kalem ucu silüeti
        val cx = w - MonoDesign.dp(context, 38).toFloat()
        val cy = h - MonoDesign.dp(context, 128).toFloat()
        val p = Path().apply {
            moveTo(cx, cy - 26f)
            lineTo(cx + 16f, cy + 6f)
            lineTo(cx, cy + 28f)
            lineTo(cx - 16f, cy + 6f)
            close()
        }
        canvas.drawPath(p, nibPaint)
        canvas.drawLine(cx, cy - 26f, cx, cy + 8f, nibPaint)
        canvas.drawCircle(cx, cy + 8f, 3.2f, nibPaint)
    }
}
