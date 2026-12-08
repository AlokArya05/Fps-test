package com.example.profpsmonitor

import android.content.Context
import android.graphics.*
import android.view.View
import kotlin.math.max

class HudOverlayView(context: Context) : View(context) {

    var isExpanded = true
    var textScale = 1.0f
    var bgAlpha = 200

    var currentFps = 0
    var onePercentLowFps = 0
    var frameTimeMs = 0f
    var refreshRateHz = 60
    var jankCount = 0
    var ramUsedMb = 0L
    var ramTotalMb = 0L
    var batteryTempC = 0f

    private val historySize = 60
    private val frameTimeHistory = FloatArray(historySize)
    private var historyIndex = 0

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f
        color = Color.argb(100, 255, 255, 255)
    }
    private val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    }
    private val subTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.MONOSPACE
        color = Color.LTGRAY
    }
    private val graphLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.CYAN
    }
    private val thresholdPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = Color.argb(120, 255, 80, 80)
        pathEffect = DashPathEffect(floatArrayOf(8f, 8f), 0f)
    }

    private val graphPath = Path()
    private val bgRect = RectF()

    fun addFrameTimeSample(ms: Float) {
        frameTimeHistory[historyIndex] = ms
        historyIndex = (historyIndex + 1) % historySize
        postInvalidateOnAnimation()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val density = resources.displayMetrics.density * textScale
        val width = if (isExpanded) (210 * density).toInt() else (115 * density).toInt()
        val height = if (isExpanded) (145 * density).toInt() else (38 * density).toInt()
        setMeasuredDimension(width, height)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val d = resources.displayMetrics.density * textScale

        bgPaint.color = Color.argb(bgAlpha, 18, 20, 26)
        bgRect.set(2f, 2f, width - 2f, height - 2f)
        canvas.drawRoundRect(bgRect, 12f * d, 12f * d, bgPaint)
        canvas.drawRoundRect(bgRect, 12f * d, 12f * d, borderPaint)

        val fpsColor = when {
            currentFps >= refreshRateHz * 0.85 -> Color.parseColor("#00E676")
            currentFps >= refreshRateHz * 0.50 -> Color.parseColor("#FFEA00")
            else -> Color.parseColor("#FF5252")
        }

        titlePaint.color = fpsColor
        titlePaint.textSize = 15f * d
        subTextPaint.textSize = 10.5f * d

        if (!isExpanded) {
            canvas.drawText("$currentFps FPS | ${refreshRateHz}Hz", 10f * d, 24f * d, titlePaint)
            return
        }

        canvas.drawText("$currentFps FPS", 12f * d, 22f * d, titlePaint)
        subTextPaint.color = Color.WHITE
        canvas.drawText("${String.format("%.1f", frameTimeMs)} ms  (${refreshRateHz}Hz)", 90f * d, 21f * d, subTextPaint)

        subTextPaint.color = Color.LTGRAY
        canvas.drawText("1% Low: $onePercentLowFps FPS   Jank: $jankCount", 12f * d, 40f * d, subTextPaint)
        canvas.drawText("RAM: ${ramUsedMb}/${ramTotalMb}MB  Bat: ${batteryTempC}°C", 12f * d, 56f * d, subTextPaint)

        val graphLeft = 12f * d
        val graphTop = 68f * d
        val graphRight = width - 12f * d
        val graphBottom = height - 12f * d
        val graphWidth = graphRight - graphLeft
        val graphHeight = graphBottom - graphTop

        val targetMs = 1000f / max(refreshRateHz, 60)
        val maxScaleMs = 50f
        val thresholdY = graphBottom - (targetMs / maxScaleMs).coerceIn(0f, 1f) * graphHeight
        canvas.drawLine(graphLeft, thresholdY, graphRight, thresholdY, thresholdPaint)

        graphPath.reset()
        val stepX = graphWidth / (historySize - 1)
        for (i in 0 until historySize) {
            val sampleIdx = (historyIndex + i) % historySize
            val sampleMs = frameTimeHistory[sampleIdx].coerceIn(0f, maxScaleMs)
            val x = graphLeft + (i * stepX)
            val y = graphBottom - (sampleMs / maxScaleMs) * graphHeight
            if (i == 0) graphPath.moveTo(x, y) else graphPath.lineTo(x, y)
        }
        graphLinePaint.color = fpsColor
        canvas.drawPath(graphPath, graphLinePaint)
    }
}
