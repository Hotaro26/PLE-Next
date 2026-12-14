package com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RenderNode
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.View
import com.drdisagree.pixellauncherenhanced.data.glass.GlassShader
import com.drdisagree.pixellauncherenhanced.xposed.hook.hookMethod
import java.util.Collections
import java.util.WeakHashMap
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.roundToInt

internal object LockscreenBackdrop {

    private const val CAPTURE_SCALE = 0.5f
    private const val CAPTURE_INTERVAL_MS = 120L

    private class Entry {
        var bitmap: Bitmap? = null
        var shader: BitmapShader? = null
        var pad = 0f
        var width = 0
        var height = 0
        var lastTime = 0L
        var lastState = 0
        var pending = false
    }

    private val entries: MutableMap<View, Entry> = Collections.synchronizedMap(WeakHashMap())
    private val executor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val wallpaperPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shaderMatrix = Matrix()
    private val shaderSrc = RectF()
    private val shaderDst = RectF()
    private val hostLoc = IntArray(2)

    @Volatile
    private var hookInstalled = false

    @Volatile
    private var capturingTarget: View? = null

    fun ensureHook() {
        if (hookInstalled) return
        synchronized(this) {
            if (hookInstalled) return
            hookInstalled = true
            View::class.java
                .hookMethod("draw")
                .parameters(Canvas::class.java)
                .suppressError()
                .runBefore { param ->
                    if (param.thisObject === capturingTarget) param.result = null
                }
        }
    }

    fun shaderFor(
        host: View,
        skipView: View,
        bounds: RectF,
        blurDp: Float,
        liquid: Boolean,
        stateExtra: Int = 0,
        onReady: () -> Unit = { host.invalidate() }
    ): BitmapShader? {
        ensureHook()
        val w = bounds.width().roundToInt()
        val h = bounds.height().roundToInt()
        if (w <= 0 || h <= 0 || !host.isAttachedToWindow || !host.isShown) return null

        val entry = entries.getOrPut(host) { Entry() }
        maybeCapture(host, skipView, bounds, w, h, blurDp, liquid, stateExtra, entry, onReady)

        val bmp = entry.bitmap ?: return null
        val shader = entry.shader ?: return null
        if (entry.width != w || entry.height != h) return null

        shaderSrc.set(0f, 0f, bmp.width.toFloat(), bmp.height.toFloat())
        shaderDst.set(
            bounds.left - entry.pad,
            bounds.top - entry.pad,
            bounds.right + entry.pad,
            bounds.bottom + entry.pad
        )
        shaderMatrix.setRectToRect(shaderSrc, shaderDst, Matrix.ScaleToFit.FILL)
        shader.setLocalMatrix(shaderMatrix)
        return shader
    }

    private fun maybeCapture(
        host: View,
        skipView: View,
        bounds: RectF,
        w: Int,
        h: Int,
        blurDp: Float,
        liquid: Boolean,
        stateExtra: Int,
        entry: Entry,
        onReady: () -> Unit
    ) {
        if (entry.pending || capturingTarget != null) return
        val root = host.rootView ?: return
        host.getLocationInWindow(hostLoc)
        val now = SystemClock.uptimeMillis()
        val state = listOf(
            hostLoc[0], hostLoc[1], bounds.left.roundToInt(), bounds.top.roundToInt(),
            w, h, blurDp.roundToInt(), liquid, stateExtra
        ).hashCode()
        if (entry.shader != null && state == entry.lastState && now - entry.lastTime < CAPTURE_INTERVAL_MS) {
            return
        }
        entry.lastState = state
        entry.lastTime = now
        entry.pending = true

        val density = host.resources.displayMetrics.density
        val pad = (blurDp * density * 0.5f).coerceAtLeast(12f * density)
        val capW = max(1, ((w + pad * 2f) * CAPTURE_SCALE).roundToInt())
        val capH = max(1, ((h + pad * 2f) * CAPTURE_SCALE).roundToInt())
        val boundsCopy = RectF(bounds)

        mainHandler.post {
            if (!host.isAttachedToWindow || !host.isShown || capturingTarget != null) {
                entry.pending = false
                return@post
            }
            val currentRoot = host.rootView
            if (currentRoot == null) {
                entry.pending = false
                return@post
            }
            host.getLocationInWindow(hostLoc)
            val originX = hostLoc[0].toFloat() + boundsCopy.left
            val originY = hostLoc[1].toFloat() + boundsCopy.top

            val node = RenderNode("pleLockscreenBackdrop")
            node.setPosition(0, 0, capW, capH)
            val drawOk = runCatching {
                val rec = node.beginRecording(capW, capH)
                try {
                    rec.scale(CAPTURE_SCALE, CAPTURE_SCALE)
                    rec.translate(pad - boundsCopy.left, pad - boundsCopy.top)
                    val wpShader = WallpaperGlass.clockGlassShader(host, 0f)
                    if (wpShader != null) {
                        wallpaperPaint.shader = wpShader
                        rec.drawRect(
                            boundsCopy.left - pad,
                            boundsCopy.top - pad,
                            boundsCopy.right + pad,
                            boundsCopy.bottom + pad,
                            wallpaperPaint
                        )
                        wallpaperPaint.shader = null
                    }
                    rec.save()
                    rec.translate(boundsCopy.left - originX, boundsCopy.top - originY)
                    capturingTarget = skipView
                    try {
                        currentRoot.draw(rec)
                    } finally {
                        capturingTarget = null
                        rec.restore()
                    }
                } finally {
                    node.endRecording()
                }
            }.isSuccess

            if (!drawOk) {
                node.discardDisplayList()
                entry.pending = false
                return@post
            }

            val rendered = runCatching { WallpaperGlass.renderNode(node, capW, capH) }.getOrNull()
            node.discardDisplayList()
            if (rendered == null) {
                entry.pending = false
                return@post
            }

            val blurRadius = if (liquid) {
                max(1, (blurDp * density * CAPTURE_SCALE * 0.18f).roundToInt())
            } else {
                max(2, (blurDp * density * CAPTURE_SCALE * 0.65f).roundToInt())
            }

            executor.execute {
                val blurred = runCatching { GlassShader.boxBlur(rendered, blurRadius) }.getOrNull() ?: rendered
                if (blurred !== rendered) rendered.recycle()
                mainHandler.post {
                    entry.pending = false
                    if (host.isAttachedToWindow) {
                        entry.bitmap = blurred
                        entry.shader = BitmapShader(blurred, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
                        entry.pad = pad
                        entry.width = w
                        entry.height = h
                        onReady()
                    }
                }
            }
        }
    }
}
