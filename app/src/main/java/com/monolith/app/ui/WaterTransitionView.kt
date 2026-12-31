package com.monolith.app.ui

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.PI
import kotlin.math.sin

/**
 * Yumuşak, çift katmanlı gri/grafit su dalgası ekran geçişi (titreme ve ani kesilme yok).
 */
class WaterRevealView(context: Context) : View(context) {

    private val backWavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MonoDesign.WAVE_BACK
        style = Paint.Style.FILL
    }
    private val frontWavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MonoDesign.WAVE_FRONT
        style = Paint.Style.FILL
    }
    private val backPath = Path()
    private val frontPath = Path()

    private var fillProgress = 0f
    private var phase = 0f
    private var waveAnimator: ValueAnimator? = null
    private var fillAnimator: ValueAnimator? = null

    init {
        visibility = GONE
        isClickable = true
        isFocusable = true
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun startReveal(onCovered: () -> Unit, onFinished: () -> Unit) {
        backWavePaint.color = MonoDesign.WAVE_BACK
        frontWavePaint.color = MonoDesign.WAVE_FRONT
        fillAnimator?.cancel()
        animate().cancel()
        alpha = 1f
        visibility = VISIBLE
        fillProgress = 0f
        startLoop()

        fillAnimator = ValueAnimator.ofFloat(0f, 1.18f).apply {
            duration = 380L
            interpolator = DecelerateInterpolator(1.7f)
            addUpdateListener { anim ->
                fillProgress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    onCovered()
                    animate()
                        .alpha(0f)
                        .setDuration(190L)
                        .setInterpolator(DecelerateInterpolator())
                        .withEndAction {
                            stopLoop()
                            alpha = 1f
                            fillProgress = 0f
                            visibility = GONE
                            onFinished()
                        }
                        .start()
                }
            })
            start()
        }
    }

    fun startDismiss(onHidden: () -> Unit) {
        backWavePaint.color = MonoDesign.WAVE_BACK
        frontWavePaint.color = MonoDesign.WAVE_FRONT
        fillAnimator?.cancel()
        animate().cancel()
        alpha = 1f
        visibility = VISIBLE
        fillProgress = 1.12f
        startLoop()

        fillAnimator = ValueAnimator.ofFloat(1.12f, -0.06f).apply {
            duration = 420L
            interpolator = DecelerateInterpolator(1.6f)
            addUpdateListener { anim ->
                fillProgress = anim.animatedValue as Float
                invalidate()
            }
            addListener(object : AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: Animator) {
                    stopLoop()
                    visibility = GONE
                    fillProgress = 0f
                    onHidden()
                }
            })
            start()
        }
    }

    private fun startLoop() {
        if (waveAnimator?.isRunning == true) return
        waveAnimator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 1600L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                phase = it.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    private fun stopLoop() {
        waveAnimator?.cancel()
        fillAnimator?.cancel()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        stopLoop()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val freq = (2.0 * PI / w.toDouble()).toFloat() * 1.35f
        val amp = MonoDesign.dp(context, 14).toFloat()

        // Arka yumuşak gri dalga
        val backY = h * (1f - (fillProgress + 0.045f))
        buildWavePath(backPath, w, h, backY, freq, amp * 1.15f, -phase * 0.9f)
        canvas.drawPath(backPath, backWavePaint)

        // Ön grafit dalga
        val frontY = h * (1f - fillProgress)
        buildWavePath(frontPath, w, h, frontY, freq, amp, phase)
        canvas.drawPath(frontPath, frontWavePaint)
    }

    private fun buildWavePath(p: Path, w: Float, h: Float, baseY: Float, freq: Float, amp: Float, ph: Float) {
        p.reset()
        p.moveTo(0f, h)
        var x = 0f
        while (x <= w + 16f) {
            val y = baseY + sin(x * freq + ph) * amp
            p.lineTo(x, y)
            x += 16f
        }
        p.lineTo(w, h)
        p.close()
    }
}

/**
 * Yumuşak köşeli, sakin dalgalanan gri-beyaz sıvı ilerleme göstergesi.
 */
class WaterProgressBar(context: Context) : View(context) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF27272C.toInt()
        style = Paint.Style.FILL
    }
    private val waveBackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x66D4D4DC.toInt()
        style = Paint.Style.FILL
    }
    private val waveFrontPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MonoDesign.SURFACE
        style = Paint.Style.FILL
    }
    private val clipPath = Path()
    private val wavePath = Path()
    private val rect = RectF()

    private var targetProgress = 0.08f
    private var currentProgress = 0.08f
    private var phase = 0f
    private var animator: ValueAnimator? = null

    init {
        startWave()
    }

    fun setProgressFraction(value: Float) {
        targetProgress = value.coerceIn(0.06f, 1f)
    }

    private fun startWave() {
        animator?.cancel()
        animator = ValueAnimator.ofFloat(0f, (2.0 * PI).toFloat()).apply {
            duration = 2000L
            repeatCount = ValueAnimator.INFINITE
            addUpdateListener {
                phase = it.animatedValue as Float
                currentProgress += (targetProgress - currentProgress) * 0.05f
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        animator?.cancel()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val radius = MonoDesign.dp(context, 16).toFloat()
        rect.set(0f, 0f, w, h)
        clipPath.reset()
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW)

        canvas.save()
        canvas.clipPath(clipPath)
        canvas.drawRect(rect, trackPaint)

        val levelY = h * (1f - currentProgress)
        val amp = MonoDesign.dp(context, 4).toFloat()
        val freq = (2.0 * PI / w.toDouble()).toFloat() * 1.8f

        // Arka saydam dalga
        wavePath.reset()
        wavePath.moveTo(0f, h)
        var x = 0f
        while (x <= w + 12f) {
            wavePath.lineTo(x, levelY - 2f + sin(x * freq - phase) * amp)
            x += 12f
        }
        wavePath.lineTo(w, h)
        wavePath.close()
        canvas.drawPath(wavePath, waveBackPaint)

        // Ön beyaz dalga
        wavePath.reset()
        wavePath.moveTo(0f, h)
        x = 0f
        while (x <= w + 12f) {
            wavePath.lineTo(x, levelY + sin(x * freq + phase) * amp)
            x += 12f
        }
        wavePath.lineTo(w, h)
        wavePath.close()
        canvas.drawPath(wavePath, waveFrontPaint)

        canvas.restore()
    }
}

/**
 * Alt ortada yer alan, zarif katmanlı gri-siyah yarım daire "Hızlı Derle" tuşu.
 */
class SemicircleBuildButton(context: Context) : View(context) {

    private val haloPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x22141416
        style = Paint.Style.FILL
    }
    private val circlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MonoDesign.INK_PRIMARY
        style = Paint.Style.FILL
    }
    private val innerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0x44FFFFFF
        style = Paint.Style.STROKE
        strokeWidth = MonoDesign.dp(context, 1).toFloat().coerceAtLeast(1.5f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MonoDesign.SURFACE
        typeface = MonoDesign.displayTypeface(true)
        textSize = MonoDesign.dp(context, 14).toFloat()
        textAlign = Paint.Align.CENTER
    }
    private val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = MonoDesign.ON_DARK_SUB
        typeface = MonoDesign.sansTypeface(false)
        textSize = MonoDesign.dp(context, 10).toFloat()
        textAlign = Paint.Align.CENTER
    }

    init {
        isClickable = true
        isFocusable = true
        MonoDesign.applyPressFeedback(this)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val radius = (w / 2f - MonoDesign.dp(context, 6)).coerceAtMost(h - MonoDesign.dp(context, 6))
        val cx = w / 2f
        val cy = h

        // Yumuşak dış hale
        canvas.drawCircle(cx, cy, radius + MonoDesign.dp(context, 6), haloPaint)
        // Ana yarım daire
        canvas.drawCircle(cx, cy, radius, circlePaint)
        // İnce iç çizgi
        canvas.drawCircle(cx, cy, radius - MonoDesign.dp(context, 5), innerRingPaint)

        canvas.drawText("Hızlı Derle", cx, h - radius * 0.46f, textPaint)
        canvas.drawText("Dosya yükle", cx, h - radius * 0.22f, subPaint)
    }
}
