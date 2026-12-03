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

    private var heightScalePct: Int = GlideHivePrefs.DEFAULT_HEIGHT_SCALE
    private var holdMs: Int = GlideHivePrefs.DEFAULT_HOLD_MS
    private var heartGlow: Boolean = GlideHivePrefs.DEFAULT_HEART_GLOW
    private var liveMidGlide: Boolean = GlideHivePrefs.DEFAULT_LIVE_MID_GLIDE
    private var isUppercase: Boolean = true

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
        color = Color.parseColor("#1E293B")
    }
    private val popupBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val popupTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
    }
    private val popupSubPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        color = Color.parseColor("#94A3B8")
    }
    private val trailPath = Path()
    private val popupRect = RectF()

    fun applyConfig(prefs: GlideHivePrefs) {
        heightScalePct = prefs.heightScale
        holdMs = prefs.holdMs
        heartGlow = prefs.heartGlow
        liveMidGlide = prefs.liveMidGlide
        requestLayout()
        invalidate()
    }

    fun setUppercase(upper: Boolean) {
        if (isUppercase != upper) {
            isUppercase = upper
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
        mainTextPaint.textSize = max(hexW * 0.42f, 28f)
        altTextPaint.textSize = max(hexW * 0.21f, 15f)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val rx = (hexW / 2f) * 0.955f
        val ry = (hexH / 2f) * 0.955f

        // 1. Draw Hexagonal Honeycomb
        for (rh in renderedHexes) {
            val isActive = activeHex === rh
            val tier = rh.def.tier

            val baseFill = if (!heartGlow) {
                Color.parseColor("#16202E")
            } else when (tier) {
                0 -> Color.parseColor("#2A2216")
                1 -> Color.parseColor("#182638")
                2 -> Color.parseColor("#141E2C")
                else -> Color.parseColor("#101824")
            }

            fillPaint.color = if (isActive) {
                if (tier == 0 && heartGlow) Color.parseColor("#4A381D") else Color.parseColor("#264362")
            } else baseFill

            strokePaint.color = if (isActive) {
                Color.parseColor("#38BDF8")
            } else if (!heartGlow) {
                Color.argb(55, 148, 163, 184)
            } else when (tier) {
                0 -> Color.argb(210, 245, 158, 11)
                1 -> Color.argb(120, 56, 189, 248)
                2 -> Color.argb(65, 148, 163, 184)
                else -> Color.argb(40, 148, 163, 184)
            }
            strokePaint.strokeWidth = when {
                isActive -> 3.5f
                tier == 0 && heartGlow -> 3.2f
                tier == 1 && heartGlow -> 2.4f
                else -> 1.8f
            }

            canvas.drawPath(rh.path, fillPaint)
            canvas.drawPath(rh.path, strokePaint)

            // Secondary corner digit / symbol legend
            val isDigit = rh.def.alt.length == 1 && rh.def.alt[0].isDigit()
            altTextPaint.color = if (isDigit) Color.parseColor("#38BDF8") else Color.parseColor("#F59E0B")
            altTextPaint.alpha = 225
            canvas.drawText(
                rh.def.alt,
                rh.cx + rx * 0.34f,
                rh.cy - ry * 0.28f,
                altTextPaint
            )

            // Main letter positioned slightly higher for better thumb visibility
            mainTextPaint.color = if (tier == 0 && heartGlow) {
                Color.parseColor("#FDE68A")
            } else {
                Color.parseColor("#F8FAFC")
            }
            val label = if (isUppercase) rh.def.key.uppercaseChar().toString() else rh.def.key.toString()
            canvas.drawText(label, rh.cx, rh.cy + hexH * 0.11f, mainTextPaint)
        }

        // 2. Draw Glowing Glide Trail
        if (trailCount >= 2 && trailAlpha > 0.01f) {
            trailPath.reset()
            trailPath.moveTo(trailPxX[0], trailPxY[0])
            for (i in 1 until trailCount) {
                trailPath.lineTo(trailPxX[i], trailPxY[i])
            }
            glowTrailPaint.color = Color.argb((72 * trailAlpha).toInt().coerceIn(0, 255), 56, 189, 248)
            glowTrailPaint.strokeWidth = max(hexW * 0.30f, 16f)
            canvas.drawPath(trailPath, glowTrailPaint)

            coreTrailPaint.color = Color.argb((235 * trailAlpha).toInt().coerceIn(0, 255), 125, 211, 252)
            coreTrailPaint.strokeWidth = max(hexW * 0.11f, 6f)
            canvas.drawPath(trailPath, coreTrailPaint)
        }

        // 3. Draw Floating Tap / Hold Preview Bubble
        val sh = startHex
        if (showPopup && !isGlide && sh != null) {
            val bw = max(hexW * 1.28f, 90f)
            val bh = max(hexH * 1.05f, 86f)
            val cx = sh.cx.coerceIn(bw / 2f + 8f, width - bw / 2f - 8f)
            val cy = max(bh / 2f + 6f, sh.cy - hexH * 0.92f)

            popupRect.set(cx - bw / 2f, cy - bh / 2f, cx + bw / 2f, cy + bh / 2f)
            popupBorderPaint.color = if (longPressTriggered) Color.parseColor("#F59E0B") else Color.parseColor("#38BDF8")
            canvas.drawRoundRect(popupRect, 24f, 24f, popupBgPaint)
            canvas.drawRoundRect(popupRect, 24f, 24f, popupBorderPaint)

            popupTextPaint.textSize = bh * 0.50f
            popupTextPaint.color = if (longPressTriggered) Color.parseColor("#FDE68A") else Color.WHITE
            val text = if (longPressTriggered) {
                sh.def.alt
            } else if (isUppercase) {
                sh.def.key.uppercaseChar().toString()
            } else {
                sh.def.key.toString()
            }
            canvas.drawText(text, cx, cy + bh * 0.08f, popupTextPaint)

            popupSubPaint.textSize = bh * 0.17f
            val sub = if (longPressTriggered) "symbol" else "hold ${sh.def.alt}"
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
            // Downsample in place if glide is unusually long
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
