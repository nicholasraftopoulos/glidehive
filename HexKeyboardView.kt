package com.glidehive.keyboard

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

class HexKeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onLetterTap(letter: Char)
        fun onSymbolTap(symbol: String)
        fun onLiveGlide(unitX: FloatArray, unitY: FloatArray, count: Int, currentChar: Char)
        fun onGlideComplete(unitX: FloatArray, unitY: FloatArray, count: Int)
        fun onHaptic(ms: Long)
    }

    var listener: Listener? = null

    private var theme: GlideHiveTheme = GlideHiveThemes.midnight
    private var isLeftHand: Boolean = false
    private var heightScalePct: Int = GlideHivePrefs.DEFAULT_HEIGHT_SCALE
    private var holdMs: Int = GlideHivePrefs.DEFAULT_HOLD_MS
    private var heartGlow: Boolean = GlideHivePrefs.DEFAULT_HEART_GLOW
    private var liveMidGlide: Boolean = GlideHivePrefs.DEFAULT_LIVE_MID_GLIDE
    private var glideGuideEnabled: Boolean = GlideHivePrefs.DEFAULT_GLIDE_GUIDE
    private var showSubLabels: Boolean = GlideHivePrefs.DEFAULT_SHOW_SUB_LABELS
    private var isUppercase: Boolean = true

    // Glide Guide next-letter glow weights ('A'..'Z' -> 0.25f..1.0f)
    private var guideWeights: Map<Char, Float> = emptyMap()

    private class RenderedHex(
        val def: HexKeyDef,
        var cx: Float = 0f,
        var cy: Float = 0f,
        val path: Path = Path()
    )

    private val renderedHexes = GlideHiveLayout.keys.map { RenderedHex(it) }
    private var hexW = 50f
    private var hexH = 56f
    private val padX = 4f
    private val padY = 8f

    // Touch & glide state
    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var startHex: RenderedHex? = null
    private var activeHex: RenderedHex? = null
    private var totalDragPx = 0f
    private var isGlide = false
    private var longPressTriggered = false
    private var showPopup = false
    private var lastLiveDispatchMs = 0L

    private val maxTrail = 256
    private val trailPxX = FloatArray(maxTrail)
    private val trailPxY = FloatArray(maxTrail)
    private val trailUX = FloatArray(maxTrail)
    private val trailUY = FloatArray(maxTrail)
    private var trailCount = 0
    private var trailAlpha = 0f

    private val handler = Handler(Looper.getMainLooper())
    private val longPressRunnable = Runnable {
        if (!isGlide && activePointerId != MotionEvent.INVALID_POINTER_ID && startHex != null) {
            longPressTriggered = true
            showPopup = true
            listener?.onHaptic(15L)
            invalidate()
        }
    }
    private val fadeRunnable = object : Runnable {
        override fun run() {
            trailAlpha -= 0.14f
            if (trailAlpha <= 0f) {
                trailAlpha = 0f
                trailCount = 0
                invalidate()
            } else {
                invalidate()
                handler.postDelayed(this, 16L)
            }
        }
    }

    // Paints
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val guideFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val guideStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val mainTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val altTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val glowTrailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val coreTrailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val popupBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val popupBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
    }
    private val popupTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val popupSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
    }
    private val trailPath = Path()
    private val popupRect = RectF()

    fun applyConfig(prefs: GlideHivePrefs) {
        theme = prefs.getTheme()
        isLeftHand = prefs.hand.equals("left", ignoreCase = true)
        heightScalePct = prefs.heightScale
        holdMs = prefs.holdMs
        heartGlow = prefs.heartGlow
        liveMidGlide = prefs.liveMidGlide
        glideGuideEnabled = prefs.glideGuide
        showSubLabels = prefs.showSubLabels
        if (width > 0) rebuildGeometry(width.toFloat())
        requestLayout()
        invalidate()
    }

    fun setUppercase(upper: Boolean) {
        if (isUppercase != upper) {
            isUppercase = upper
            invalidate()
        }
    }

    fun setGuideWeights(weights: Map<Char, Float>) {
        if (guideWeights != weights) {
            guideWeights = weights
            invalidate()
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val hScale = heightScalePct / 100f
        val hw = max(1f, (w - padX * 2f) / 7f)
        val hh = hw * 1.1547f * hScale
        val rowDy = hh * 0.75f
        val totalH = (hh + 3f * rowDy + padY * 2f).toInt()
        setMeasuredDimension(w, max(totalH, 160))
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildGeometry(w.toFloat())
    }

    private fun rebuildGeometry(w: Float) {
        if (w <= 0f) return
        val hScale = heightScalePct / 100f
        hexW = (w - padX * 2f) / 7f
        hexH = hexW * 1.1547f * hScale
        val rowDy = hexH * 0.75f
        val rx = (hexW / 2f) * 0.955f
        val ry = (hexH / 2f) * 0.955f

        for (rh in renderedHexes) {
            rh.cx = padX + (rh.def.ux + 0.5f) * hexW
            rh.cy = padY + hexH / 2f + rh.def.row * rowDy
            rh.path.reset()
            for (i in 0 until 6) {
                val rad = Math.toRadians((60 * i - 90).toDouble())
                val px = rh.cx + rx * cos(rad).toFloat()
                val py = rh.cy + ry * sin(rad).toFloat()
                if (i == 0) rh.path.moveTo(px, py) else rh.path.lineTo(px, py)
            }
            rh.path.close()
        }
        mainTextPaint.textSize = max(hexW * 0.40f, 27f)
        altTextPaint.textSize = max(hexW * 0.21f, 15f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rx = (hexW / 2f) * 0.955f
        val ry = (hexH / 2f) * 0.955f
        val mainCenterOffsetY = -(mainTextPaint.ascent() + mainTextPaint.descent()) * 0.5f
        val altCenterOffsetY = -(altTextPaint.ascent() + altTextPaint.descent()) * 0.5f

        // Hand-aware midline offsets:
        // Right-handed -> every sub-label sits on the LEFT midline, main letter nudged slightly right.
        // Left-handed  -> every sub-label mirrors to the RIGHT midline, main letter nudged slightly left.
        // Zero divider line between sub-label and main letter.
        val subOffsetX = if (isLeftHand) rx * 0.48f else -rx * 0.48f
        val mainOffsetX = if (!showSubLabels) 0f else if (isLeftHand) -rx * 0.14f else rx * 0.14f

        val guideR = Color.red(theme.guideGlow)
        val guideG = Color.green(theme.guideGlow)
        val guideB = Color.blue(theme.guideGlow)

        // 1. Draw Hexagonal Honeycomb
        for (rh in renderedHexes) {
            val isActive = activeHex === rh
            val tier = rh.def.tier

            val baseFill = if (!heartGlow) {
                theme.keyFillUniform
            } else when (tier) {
                0 -> theme.keyFillTier0
                1 -> theme.keyFillTier1
                2 -> theme.keyFillTier2
                else -> theme.keyFillTier3
            }

            fillPaint.color = if (isActive) {
                if (tier == 0 && heartGlow) theme.keyActiveHeartFill else theme.keyActiveFill
            } else {
                baseFill
            }

            strokePaint.color = if (isActive) {
                theme.activeStroke
            } else if (!heartGlow) {
                theme.strokeUniform
            } else when (tier) {
                0 -> theme.strokeTier0
                1 -> theme.strokeTier1
                2 -> theme.strokeTier2
                else -> theme.strokeTier3
            }
            strokePaint.strokeWidth = when {
                isActive -> 3.8f
                tier == 0 && heartGlow -> 3.2f
                tier == 1 && heartGlow -> 2.4f
                else -> 1.8f
            }

            canvas.drawPath(rh.path, fillPaint)
            canvas.drawPath(rh.path, strokePaint)

            // Optional Glide Guide next-letter glow ring
            if (glideGuideEnabled && !isActive) {
                val guideW = guideWeights[rh.def.key.uppercaseChar()] ?: 0f
                if (guideW > 0.05f) {
                    val fillAlpha = ((if (theme.isDark) 34 else 42) * guideW).toInt().coerceIn(8, 70)
                    guideFillPaint.color = Color.argb(fillAlpha, guideR, guideG, guideB)
                    canvas.drawPath(rh.path, guideFillPaint)

                    val strokeAlpha = (95 + 150 * guideW).toInt().coerceIn(95, 245)
                    guideStrokePaint.color = Color.argb(strokeAlpha, guideR, guideG, guideB)
                    guideStrokePaint.strokeWidth = 2.6f + 1.8f * guideW
                    canvas.drawPath(rh.path, guideStrokePaint)
                }
            }

            // Secondary midline digit / symbol legend (clean open spacing, no divider line)
            if (showSubLabels && rh.def.alt.isNotEmpty()) {
                val isDigit = rh.def.alt.length == 1 && rh.def.alt[0].isDigit()
                altTextPaint.color = if (isDigit) theme.altDigit else theme.altSymbol
                altTextPaint.alpha = 235

                // Anchor underscore slightly lower than midline so '-' and '_' are unmistakable
                val extraAltY = if (rh.def.alt == "_") ry * 0.22f else 0f
                canvas.drawText(
                    rh.def.alt,
                    rh.cx + subOffsetX,
                    rh.cy + altCenterOffsetY + extraAltY,
                    altTextPaint
                )
            }

            // Main letter cleanly centred vertically and gently offset away from sub-label
            mainTextPaint.color = if (tier == 0 && heartGlow) theme.heartText else theme.mainText
            val label = if (isUppercase) rh.def.key.uppercaseChar().toString() else rh.def.key.toString()
            canvas.drawText(
                label,
                rh.cx + mainOffsetX,
                rh.cy + mainCenterOffsetY,
                mainTextPaint
            )
        }

        // 2. Draw Glowing Glide Trail
        if (trailCount >= 2 && trailAlpha > 0.01f) {
            trailPath.reset()
            trailPath.moveTo(trailPxX[0], trailPxY[0])
            for (i in 1 until trailCount) {
                trailPath.lineTo(trailPxX[i], trailPxY[i])
            }
            val glowAlpha = ((if (theme.isDark) 78 else 65) * trailAlpha).toInt().coerceIn(0, 255)
            glowTrailPaint.color = Color.argb(
                glowAlpha,
                Color.red(theme.trailGlow),
                Color.green(theme.trailGlow),
                Color.blue(theme.trailGlow)
            )
            glowTrailPaint.strokeWidth = max(hexW * 0.30f, 16f)
            canvas.drawPath(trailPath, glowTrailPaint)

            val coreAlpha = (235 * trailAlpha).toInt().coerceIn(0, 255)
            coreTrailPaint.color = Color.argb(
                coreAlpha,
                Color.red(theme.trailCore),
                Color.green(theme.trailCore),
                Color.blue(theme.trailCore)
            )
            coreTrailPaint.strokeWidth = max(hexW * 0.11f, 6f)
            canvas.drawPath(trailPath, coreTrailPaint)
        }

        // 3. Draw Floating Tap / Hold Preview Bubble
        val sh = startHex
        if (showPopup && !isGlide && sh != null) {
            val bw = max(hexW * 1.34f, 96f)
            val bh = max(hexH * 1.08f, 90f)
            val cx = sh.cx.coerceIn(bw / 2f + 8f, width - bw / 2f - 8f)
            val cy = max(bh / 2f + 6f, sh.cy - hexH * 0.94f)

            popupRect.set(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f)
            popupBgPaint.color = theme.popupBg
            popupBorderPaint.color = if (longPressTriggered) theme.altSymbol else theme.activeStroke
            canvas.drawRoundRect(popupRect, 24f, 24f, popupBgPaint)
            canvas.drawRoundRect(popupRect, 24f, 24f, popupBorderPaint)

            popupTextPaint.textSize = bh * 0.48f
            popupTextPaint.color = if (longPressTriggered) theme.altSymbol else theme.popupText
            val text = if (longPressTriggered) {
                sh.def.alt
            } else if (isUppercase) {
                sh.def.key.uppercaseChar().toString()
            } else {
                sh.def.key.toString()
            }
            canvas.drawText(text, cx, cy + bh * 0.08f, popupTextPaint)

            popupSubPaint.textSize = bh * 0.17f
            popupSubPaint.color = theme.popupSubText
            val sub = if (longPressTriggered) {
                when {
                    sh.def.alt == "-" -> "hyphen"
                    sh.def.alt == "_" -> "underscore"
                    sh.def.alt.length == 1 && sh.def.alt[0].isDigit() -> "number"
                    else -> "symbol"
                }
            } else {
                "hold ${sh.def.alt}"
            }
            canvas.drawText(sub, cx, cy + bh * 0.36f, popupSubPaint)
        }
    }

    private fun nearestHex(px: Float, py: Float): RenderedHex {
        var best = renderedHexes[0]
        var bestD = Float.MAX_VALUE
        for (rh in renderedHexes) {
            val dx = rh.cx - px
            val dy = rh.cy - py
            val d = dx * dx + dy * dy
            if (d < bestD) {
                bestD = d
                best = rh
            }
        }
        return best
    }

    private fun pixelToUnitX(px: Float): Float = (px - padX) / hexW - 0.5f

    private fun pixelToUnitY(py: Float): Float {
        val rowDy = hexH * 0.75f
        return ((py - padY - hexH / 2f) / rowDy) * 0.866f
    }

    private fun appendTrailPoint(x: Float, y: Float) {
        if (trailCount < maxTrail) {
            trailPxX[trailCount] = x
            trailPxY[trailCount] = y
            trailUX[trailCount] = pixelToUnitX(x)
            trailUY[trailCount] = pixelToUnitY(y)
            trailCount++
        } else {
            var j = 0
            for (i in 0 until maxTrail step 2) {
                trailPxX[j] = trailPxX[i]
                trailPxY[j] = trailPxY[i]
                trailUX[j] = trailUX[i]
                trailUY[j] = trailUY[i]
                j++
            }
            trailCount = j
            trailPxX[trailCount] = x
            trailPxY[trailCount] = y
            trailUX[trailCount] = pixelToUnitX(x)
            trailUY[trailCount] = pixelToUnitY(y)
            trailCount++
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                handler.removeCallbacks(fadeRunnable)
                handler.removeCallbacks(longPressRunnable)
                activePointerId = event.getPointerId(0)

                val x = event.x.coerceIn(0f, width.toFloat())
                val y = event.y.coerceIn(0f, height.toFloat())
                val hex = nearestHex(x, y)

                startHex = hex
                activeHex = hex
                totalDragPx = 0f
                isGlide = false
                longPressTriggered = false
                showPopup = true
                trailCount = 0
                trailAlpha = 1f
                appendTrailPoint(x, y)

                listener?.onHaptic(7L)
                handler.postDelayed(longPressRunnable, holdMs.toLong())
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val pIdx = event.findPointerIndex(activePointerId)
                if (pIdx < 0) return true

                val x = event.getX(pIdx).coerceIn(0f, width.toFloat())
                val y = event.getY(pIdx).coerceIn(0f, height.toFloat())
                val prevX = if (trailCount > 0) trailPxX[trailCount - 1] else x
                val prevY = if (trailCount > 0) trailPxY[trailCount - 1] else y
                val step = hypot(x - prevX, y - prevY)
                if (step < 3.5f) return true

                totalDragPx += step
                appendTrailPoint(x, y)

                val hex = nearestHex(x, y)
                val sh = startHex
                if (!isGlide && sh != null && (totalDragPx > hexW * 0.42f || hex.def.key != sh.def.key)) {
                    isGlide = true
                    longPressTriggered = false
                    showPopup = false
                    handler.removeCallbacks(longPressRunnable)
                }

                if (isGlide) {
                    if (activeHex !== hex) {
                        activeHex = hex
                        listener?.onHaptic(4L)
                    }
                    val now = SystemClock.uptimeMillis()
                    if (liveMidGlide && trailCount >= 3 && now - lastLiveDispatchMs >= 65L) {
                        lastLiveDispatchMs = now
                        listener?.onLiveGlide(
                            trailUX.copyOf(trailCount),
                            trailUY.copyOf(trailCount),
                            trailCount,
                            hex.def.key
                        )
                    }
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                val wasCancel = event.actionMasked == MotionEvent.ACTION_CANCEL
                val sh = startHex
                val wasGlide = isGlide
                val wasLong = longPressTriggered
                val finalCount = trailCount
                val finalUX = if (wasGlide && finalCount >= 2) trailUX.copyOf(finalCount) else null
                val finalUY = if (wasGlide && finalCount >= 2) trailUY.copyOf(finalCount) else null

                activePointerId = MotionEvent.INVALID_POINTER_ID
                activeHex = null
                showPopup = false

                if (!wasCancel) {
                    if (wasGlide && finalUX != null && finalUY != null) {
                        handler.post(fadeRunnable)
                        listener?.onGlideComplete(finalUX, finalUY, finalCount)
                    } else {
                        trailCount = 0
                        trailAlpha = 0f
                        if (sh != null) {
                            if (wasLong) {
                                listener?.onSymbolTap(sh.def.alt)
                            } else {
                                listener?.onLetterTap(sh.def.key)
                            }
                        }
                    }
                } else {
                    trailCount = 0
                    trailAlpha = 0f
                }
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        handler.removeCallbacksAndMessages(null)
    }
}
