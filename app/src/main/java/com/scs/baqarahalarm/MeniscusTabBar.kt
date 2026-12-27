package com.scs.baqarahalarm

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.util.AttributeSet
import android.view.Choreographer
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.withSave
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Meniscus — Liquid bottom tab bar (native port of the Code and Chill
 * React component). Bar ki top edge liquid surface hai: selected tab ek bead
 * hai jiske neeche surface dip karta hai. Ek critically damped spring drives
 * karta hai — no overshoot, no wobble. Bead ko drag bhi kar sakte hain.
 */
class MeniscusTabBar @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    data class Tab(
        val label: String,
        val accent: Int,          // bead color while selected
        val icon: Drawable?       // 24dp stroke-style vector
    )

    interface Listener {
        fun onTabSelected(index: Int)
    }

    // ---- API ----
    var tabs: List<Tab> = emptyList()
        set(value) { field = value; recomputeGeometry(); invalidate() }

    var selected = 0
        set(value) {
            val v = if (value in tabs.indices) value else 0
            field = v
            if (slots.isNotEmpty()) jumpTo(slots[v], animate = true)
        }

    var listener: Listener? = null
    var stiffness = 140f          // lower = slower tap spring
    var liquid = 1f               // 0..1.5 — surface lean/stretch with speed

    /** Monet/Material You: wallpaper se extracted primary color — bead/glow/labels pe lagana */
    var dynamicAccent: Int? = null
        set(value) {
            field = value
            invalidate()
        }

    // ---- Palette (app ke emerald/gold theme ke saath — day/night dono) ----
    // Hardcoded colors nahi: resources se resolve — light theme me bar tab
    // light surface pe draw hoga, dark me original emerald-night look.
    private var plateHi = 0xFF12241E.toInt()
    private var plateLo = 0xFF0A1714.toInt()
    private var iconOff = 0xFF9DB5AB.toInt()
    private var iconOn = 0xFF0A1714.toInt()

    private fun resolvePalette() {
        // FQ names: class ka geometry member `R` (Float) R-class ko shadow karta hai
        plateHi = androidx.core.content.ContextCompat.getColor(context, com.scs.baqarahalarm.R.color.card_bg)
        plateLo = androidx.core.content.ContextCompat.getColor(context, com.scs.baqarahalarm.R.color.bg_dark)
        iconOff = androidx.core.content.ContextCompat.getColor(context, com.scs.baqarahalarm.R.color.text_muted)
        iconOn = androidx.core.content.ContextCompat.getColor(context, com.scs.baqarahalarm.R.color.bead_icon)
        // Cached shaders purge — naye colors ke saath rebuild hon
        plateShaderH = Float.MIN_VALUE
        beadShaderKey = -1L
        invalidate()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        resolvePalette()
    }

    // ---- Geometry (sab bar ke measured size se derive hota hai) ----
    private var R = 17f
    private var D = 56f
    private var RB = 34f
    private var S = 12f
    private var slots = FloatArray(0)
    private var span = 80f

    // ---- Simulation state (React ke bahar, refs ki tarah) ----
    private var x = 0f
    private var vel = 0f
    private var targetX = 0f
    private var dragging = false
    private var loopRunning = false
    private var lastFrameNanos = 0L

    private val platePath = Path()
    private val platePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = 0x33FFFFFF
    }
    private val beadPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    // Shader cache — onDraw har frame naya gradient allocate nahi karega
    // (lint DrawAllocation): rebuild sirf jab size/accent badle.
    private var plateShaderH = Float.MIN_VALUE
    private var beadShaderKey = -1L
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        textSize = 12f
        isFakeBoldText = true
        letterSpacing = 0.06f
    }
    private val iconTintOff = iconOff

    private val choreographer = Choreographer.getInstance()
    private val frameCallback = Choreographer.FrameCallback { nanos ->
        step(nanos)
    }

    // ---------------------------------------------------------------- geometry

    private fun dp(v: Float): Float = v * resources.displayMetrics.density

    /** Shoulder(s) tangent to top edge (y=0) + bowl(rb) centred at (·,0) */
    private fun reach(s: Float, rb: Float): Float =
        sqrt(max((s + rb) * (s + rb) - s * s, 1f))

    private fun recomputeGeometry() {
        if (width == 0 || height == 0 || tabs.isEmpty()) return
        val W = width.toFloat()
        val H = height.toFloat()
        R = (H * 0.2f).coerceIn(dp(13f), dp(20f))
        span = if (tabs.size > 1) (W - 2 * max(dp(46f), W * 0.105f)) / (tabs.size - 1)
               else W / 3f
        val pad = max(dp(46f), W * 0.105f)
        slots = FloatArray(tabs.size) { i ->
            pad + i * (W - 2 * pad) / max(tabs.size - 1, 1)
        }
        var d = min(H * 0.68f, span * 0.78f)
        val room = slots.firstOrNull()?.let { it - R - dp(6f) } ?: d
        for (k in 0 until 3) {
            val hw = reach(d * 0.22f, d / 2 + dp(6f))
            if (hw <= room) break
            d *= room / hw
        }
        D = max(d, dp(30f))
        S = D * 0.22f
        RB = D / 2 + dp(6f)
        labelPaint.textSize = dp(11f)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        recomputeGeometry()
        if (slots.isNotEmpty()) {
            targetX = slots[selected.coerceIn(slots.indices)]
            x = targetX
            vel = 0f
        }
    }

    // ---------------------------------------------------------------- socket path

    private data class Wing(val sx: Float, val tx: Float, val ty: Float)

    private fun wing(bx: Float, s: Float, side: Int, rb: Float): Wing {
        val L = s + rb
        val sx = bx + side * reach(s, rb)
        return Wing(sx, sx + (bx - sx) / L * s, s + (0f - s) / L * s)
    }

    private fun sampleArc(path: Path, cx: Float, cy: Float, r: Float, a0: Double, a1: Double) {
        val steps = 14
        for (i in 1..steps) {
            val a = a0 + (a1 - a0) * i / steps
            path.lineTo((cx + r * cos(a)).toFloat(), (cy + r * sin(a)).toFloat())
        }
    }

    /** Plate outline with the liquid socket cut into the top edge. */
    private fun socketPath(bx: Float, sL: Float, sR: Float): Path {
        val W = width.toFloat(); val H = height.toFloat()
        val A = wing(bx, sL, -1, RB)
        val B = wing(bx, sR, 1, RB)
        val p = platePath
        p.reset()

        p.moveTo(0f, R)
        sampleArc(p, R, R, R, Math.PI, Math.PI * 1.5)                       // TL corner
        p.lineTo(A.sx.coerceIn(R, W - R), 0f)
        // Left shoulder (convex, top edge se neeche)
        sampleArc(p, A.sx, sL, sL, -Math.PI / 2,
            atan2(A.ty - sL, A.tx - A.sx).toDouble())
        // Bowl (concave, bead ko wrap karta hai)
        sampleArc(p, bx, 0f, RB, atan2(A.ty, A.tx - bx).toDouble(),
            atan2(B.ty, B.tx - bx).toDouble())
        // Right shoulder
        sampleArc(p, B.sx, sR, sR, atan2(B.ty - sR, B.tx - B.sx).toDouble(),
            -Math.PI / 2)
        p.lineTo((W - R).coerceAtLeast(R), 0f)
        sampleArc(p, W - R, R, R, -Math.PI / 2, 0.0)                          // TR corner
        p.lineTo(W, H - R)
        sampleArc(p, W - R, H - R, R, 0.0, Math.PI / 2)                       // BR corner
        p.lineTo(R, H)
        sampleArc(p, R, H - R, R, Math.PI / 2, Math.PI)                        // BL corner
        p.close()
        return p
    }

    // ---------------------------------------------------------------- spring loop

    private fun smooth(t: Float) = t * t * (3f - 2f * t)

    private fun ensureLoop() {
        if (loopRunning) return
        loopRunning = true
        lastFrameNanos = System.nanoTime()
        choreographer.postFrameCallback(frameCallback)
    }

    private fun step(nowNanos: Long) {
        var dt = min((nowNanos - lastFrameNanos) / 1_000_000_000f, 1f / 30f)
        lastFrameNanos = nowNanos
        val K = if (dragging) 900f else stiffness
        val C = 2f * sqrt(K)   // critically damped (ζ = 1)
        var remaining = dt
        while (remaining > 0f) {
            val h = min(remaining, 1f / 240f)
            vel += (-K * (x - targetX) - C * vel) * h
            x += vel * h
            remaining -= h
        }
        invalidate()
        if (abs(x - targetX) > 0.05f || abs(vel) > 0.6f || dragging) {
            choreographer.postFrameCallback(frameCallback)
        } else {
            x = targetX; vel = 0f
            loopRunning = false
        }
    }

    private fun jumpTo(to: Float, animate: Boolean) {
        targetX = to
        if (!animate) {
            x = to; vel = 0f
            invalidate()
            return
        }
        ensureLoop()
    }

    // ---------------------------------------------------------------- touch

    private var downX = 0f
    private var downY = 0f
    private var moved = false

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (slots.isEmpty()) return false
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.x; downY = e.y; moved = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!moved && abs(e.x - downX) > dp(7f)) {
                    moved = true; dragging = true
                }
                if (dragging) {
                    targetX = e.x.coerceIn(slots.first(), slots.last())
                    ensureLoop()
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    // Release pe nearest tab pe snap
                    val near = nearestSlot(targetX)
                    select(near)
                    performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                } else if (!moved && e.y >= 0) {
                    // Tap: DOWN position se select (jitter se wrong tab na chale)
                    select(nearestSlot(downX))
                    performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                    performClick()
                }
                return true
            }
        }
        return super.onTouchEvent(e)
    }

    private fun nearestSlot(x: Float): Int {
        var near = 0; var nd = Float.MAX_VALUE
        slots.forEachIndexed { i, s ->
            val d = abs(x - s)
            if (d < nd) { nd = d; near = i }
        }
        return near
    }

    private fun select(i: Int) {
        val n = ((i % tabs.size) + tabs.size) % tabs.size
        val changed = n != selected
        selected = n
        android.util.Log.d("MeniscusTabBar", "select index=$n (was $selected), tabs=${tabs.size}, slots=${slots.toList()}")
        if (changed) listener?.onTabSelected(n)
        jumpTo(slots[n], animate = true)
    }

    // ---------------------------------------------------------------- draw

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (tabs.isEmpty() || width == 0) return
        if (slots.size != tabs.size) recomputeGeometry()
        val H = height.toFloat()

        // q = signed speed — socket direction me lean karta hai
        val q = (vel / 1100f).coerceIn(-1f, 1f) * (if (dragging) 0.5f else 1f) * liquid
        val mag = abs(q)
        val sL = (S * (1f + 0.06f * mag + 0.4f * q)).coerceIn(S * 0.55f, S * 2.1f)
        val sR = (S * (1f + 0.06f * mag - 0.4f * q)).coerceIn(S * 0.55f, S * 2.1f)

        val path = socketPath(x, sL, sR)

        // Plate — shader rebuild sirf height badalne par
        if (plateShaderH != H) {
            plateShaderH = H
            platePaint.shader = LinearGradient(
                0f, 0f, 0f, H, plateHi, plateLo, Shader.TileMode.CLAMP
            )
        }
        canvas.drawPath(path, platePaint)
        canvas.drawPath(path, rimPaint)

        // Bead: volume-preserving squash ke saath
        val sx = 1f + 0.06f * min(mag, 1f)
        val accent = dynamicAccent ?: tabs[selected.coerceIn(slots.indices)].accent
        // Glow + bead shaders rebuild sirf accent/geometry badalne par
        val beadKey = (accent.toLong() shl 20) + D.toRawBits()
        if (beadShaderKey != beadKey) {
            beadShaderKey = beadKey
            glowPaint.shader = RadialGradient(
                0f, 0f, D * 0.9f,
                intArrayOf(
                    (accent and 0x00FFFFFF) or 0x52000000,
                    (accent and 0x00FFFFFF) or 0x00000000,
                    0
                ),
                floatArrayOf(0.4f, 0.75f, 1f), Shader.TileMode.CLAMP
            )
            beadPaint.shader = RadialGradient(
                -D * 0.2f, -D * 0.35f, D * 0.75f,
                intArrayOf(
                    blend(accent, Color.WHITE, 0.45f),
                    accent,
                    darken(accent, 0.75f)
                ),
                floatArrayOf(0f, 0.62f, 1f), Shader.TileMode.CLAMP
            )
        }

        canvas.withSave {
            translate(x, 0f)
            scale(sx, 1f / sx)

            // Glow
            drawCircle(0f, 0f, D * 0.9f, glowPaint)

            // Bead body — accent + white sheen
            drawCircle(0f, 0f, D / 2f, beadPaint)
            // Rim
            rimPaint.style = Paint.Style.STROKE
            drawCircle(0f, 0f, D / 2f, rimPaint)
        }

        // Icons + labels: bead ke paas aate hi rise karte hain
        val iconSize = dp(26f)
        val rise = H / 2f
        tabs.forEachIndexed { i, tab ->
            val dx = abs(x - slots[i])
            val t = smooth((1f - dx / (span * 0.55f)).coerceIn(0f, 1f))
            val cy = H * 0.56f - t * rise * 0.62f

            tab.icon?.mutate()?.let { ic ->
                ic.setBounds(
                    (slots[i] - iconSize / 2).toInt(),
                    (cy - iconSize / 2).toInt(),
                    (slots[i] + iconSize / 2).toInt(),
                    (cy + iconSize / 2).toInt()
                )
                val tint = blend(iconTintOff, iconOn, t)
                ic.setTint(tint)
                ic.alpha = 255
                ic.draw(canvas)
            }

            // Label: hamesha dikhti hai — active tab full accent, inactive dimmed
            labelPaint.color = accent
            labelPaint.alpha = if (t > 0.08f) 255 else 150
            canvas.drawText(tab.label, slots[i], H * 0.86f, labelPaint)
        }
    }

    private fun blend(from: Int, to: Int, t: Float): Int {
        val a = (from ushr 24) + (((to ushr 24) - (from ushr 24)) * t).toInt()
        val r = (from ushr 16 and 255) + (((to ushr 16 and 255) - (from ushr 16 and 255)) * t).toInt()
        val g = (from ushr 8 and 255) + (((to ushr 8 and 255) - (from ushr 8 and 255)) * t).toInt()
        val b = (from and 255) + (((to and 255) - (from and 255)) * t).toInt()
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun darken(c: Int, f: Float): Int {
        val r = ((c ushr 16 and 255) * f).toInt()
        val g = ((c ushr 8 and 255) * f).toInt()
        val b = ((c and 255) * f).toInt()
        return (c and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
    }
}
