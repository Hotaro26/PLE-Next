package com.drdisagree.pixellauncherenhanced.xposed.mods

import android.annotation.SuppressLint
import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import androidx.core.graphics.ColorUtils
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_SHORTCUT_BACKGROUND
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_SHORTCUT_BLUR_RADIUS
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_SHORTCUT_BLUR_TINT
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_SHORTCUT_GLASS_TINT
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_SHORTCUT_SIZE
import com.drdisagree.pixellauncherenhanced.data.common.PanelBackground
import com.drdisagree.pixellauncherenhanced.data.glass.GlassStyle
import com.drdisagree.pixellauncherenhanced.data.glass.GlassTarget
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.LockscreenBackdrop
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.WallpaperGlass
import com.drdisagree.pixellauncherenhanced.xposed.core.LoadedPackage
import com.drdisagree.pixellauncherenhanced.xposed.core.ModPack
import com.drdisagree.pixellauncherenhanced.xposed.hook.findClass
import com.drdisagree.pixellauncherenhanced.xposed.hook.hookMethod
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.BatterySaverHelper
import com.drdisagree.pixellauncherenhanced.xposed.prefs.XPrefs.Xprefs
import com.drdisagree.pixellauncherenhanced.xposed.reflection.callMethodSilently
import com.drdisagree.xmorphclock.engine.render.TextGlassRenderer
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.min
import kotlin.math.roundToInt

class SystemUILockscreenShortcutBlur(context: Context) : ModPack(context) {

    private var enabled = false
    private var liquid = false
    private var sizeScale = 1f
    private var blurDp = DEFAULT_BLUR
    private var tintPercent = DEFAULT_TINT
    private var style = GlassStyle.DEFAULT
    private var batterySaver = BatterySaverHelper.Config()
    private var textGlassRenderer: TextGlassRenderer? = null
    private var installing = false
    private val trackedButtons: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val baseSizes: MutableMap<View, Pair<Int, Int>> = Collections.synchronizedMap(WeakHashMap())
    private var startButtonId = 0
    private var endButtonId = 0

    override fun updatePrefs(vararg key: String) {
        Xprefs.apply {
            val background = PanelBackground.supported(getString(LOCKSCREEN_SHORTCUT_BACKGROUND, PanelBackground.OFF))
            enabled = background != PanelBackground.OFF
            liquid = background == PanelBackground.LIQUID
            sizeScale = (getSliderInt(LOCKSCREEN_SHORTCUT_SIZE, 100) / 100f).coerceIn(0.5f, 1.5f)
            blurDp = getSliderInt(LOCKSCREEN_SHORTCUT_BLUR_RADIUS, DEFAULT_BLUR)
            tintPercent = if (liquid) {
                getSliderInt(LOCKSCREEN_SHORTCUT_GLASS_TINT, 20)
            } else {
                getSliderInt(LOCKSCREEN_SHORTCUT_BLUR_TINT, DEFAULT_TINT)
            }
            style = GlassTarget.LOCKSCREEN_SHORTCUT.readStyle(this::getSliderInt, this::getInt)
            batterySaver = BatterySaverHelper.readConfig(this)
        }
        WallpaperGlass.onOffsetsChanged()
        trackedButtons.toList().forEach { button ->
            button.post {
                applyShortcutSize(button)
                if (enabled) installBlurBackground(button)
                button.background?.invalidateSelf()
                button.invalidate()
            }
        }
    }

    @SuppressLint("DiscouragedApi")
    override fun handleLoadPackage(loadedPackage: LoadedPackage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        val launchableImageViewClass = findClass(
            "com.android.systemui.animation.view.LaunchableImageView",
            suppressError = true
        ) ?: return

        launchableImageViewClass
            .hookMethod("onAttachedToWindow")
            .suppressError()
            .runAfter { param ->
                val view = param.thisObject as? View ?: return@runAfter
                if (!view.isLockscreenShortcut()) return@runAfter
                trackedButtons.add(view)
                applyShortcutSize(view)
                view.post { applyShortcutSize(view) }
                if (enabled) installBlurBackground(view)
            }

        View::class.java
            .hookMethod("setBackgroundDrawable")
            .parameters(Drawable::class.java)
            .suppressError()
            .runAfter { param ->
                if (installing) return@runAfter
                val view = param.thisObject as? View ?: return@runAfter
                if (!launchableImageViewClass.isInstance(view)) return@runAfter
                if (!view.isLockscreenShortcut()) return@runAfter
                trackedButtons.add(view)
                applyShortcutSize(view)
                view.post { applyShortcutSize(view) }
                if (enabled) installBlurBackground(view)
            }
    }

    @SuppressLint("DiscouragedApi")
    private fun View.isLockscreenShortcut(): Boolean {
        if (id == View.NO_ID) return false
        if (startButtonId == 0) {
            startButtonId = resources.getIdentifier("start_button", "id", context.packageName)
        }
        if (endButtonId == 0) {
            endButtonId = resources.getIdentifier("end_button", "id", context.packageName)
        }
        return (startButtonId != 0 && id == startButtonId) || (endButtonId != 0 && id == endButtonId)
    }

    private fun applyShortcutSize(view: View) {
        val lp = view.layoutParams ?: return
        val base = baseSizes[view] ?: run {
            val w = lp.width.takeIf { it > 0 } ?: view.width.takeIf { it > 0 } ?: return
            val h = lp.height.takeIf { it > 0 } ?: view.height.takeIf { it > 0 } ?: return
            (w to h).also { baseSizes[view] = it }
        }
        val targetW = (base.first * sizeScale).roundToInt().coerceAtLeast(1)
        val targetH = (base.second * sizeScale).roundToInt().coerceAtLeast(1)
        if (lp.width != targetW || lp.height != targetH) {
            lp.width = targetW
            lp.height = targetH
            view.layoutParams = lp
            view.requestLayout()
        }
        view.scaleX = 1f
        view.scaleY = 1f
    }

    private fun installBlurBackground(view: View) {
        val current = view.background
        if (current is LockscreenBlurDrawable) return

        installing = true
        try {
            view.background = LockscreenBlurDrawable(view, current)
        } finally {
            installing = false
        }
    }

    private inner class LockscreenBlurDrawable(
        private val host: View,
        private val original: Drawable?
    ) : Drawable() {

        private var blurDrawable: Drawable? = null
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val circleRect = RectF()
        private val circlePath = Path()
        private var currentAlpha = 255

        override fun draw(canvas: Canvas) {
            if (!enabled) {
                original?.bounds = bounds
                original?.alpha = currentAlpha
                original?.draw(canvas)
                return
            }

            if (bounds.isEmpty || !host.isAttachedToWindow) return

            val opacity = currentAlpha / 255f
            if (batterySaver.enabled && batterySaver.lockscreenShortcut) {
                BatterySaverHelper.drawStaticCircle(
                    canvas, bounds, fillPaint, host.context, batterySaver, opacity
                )
                return
            }

            val density = host.resources.displayMetrics.density
            val radius = min(bounds.width(), bounds.height()) / 2f
            val cx = bounds.exactCenterX()
            val cy = bounds.exactCenterY()
            val isNight = (host.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES

            val activated = host.isActivated || host.isSelected
            val tintAlpha = (tintPercent.coerceIn(0, 100) * 255 / 100)
            val fillColor = when {
                activated -> ColorUtils.setAlphaComponent(
                    if (isNight) Color.WHITE else Color.BLACK,
                    (maxOf(130, tintAlpha) * opacity).roundToInt().coerceIn(0, 255)
                )

                tintAlpha <= 0 -> Color.TRANSPARENT

                isNight -> ColorUtils.setAlphaComponent(
                    Color.BLACK,
                    (tintAlpha * opacity).roundToInt().coerceIn(0, 255)
                )

                else -> ColorUtils.setAlphaComponent(
                    Color.WHITE,
                    (tintAlpha * opacity).roundToInt().coerceIn(0, 255)
                )
            }

            circleRect.set(bounds)
            val liveShader = LockscreenBackdrop.shaderFor(
                host = host,
                skipView = host,
                bounds = circleRect,
                blurDp = blurDp.toFloat(),
                liquid = liquid,
                stateExtra = style.saturation.roundToInt()
            ) { invalidateSelf() }

            if (liquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val glassShader = liveShader ?: WallpaperGlass.clockGlassShader(host, blurDp * density)
                if (glassShader != null) {
                    val renderer = textGlassRenderer ?: TextGlassRenderer().also { textGlassRenderer = it }
                    circlePath.reset()
                    circlePath.addOval(circleRect, Path.Direction.CW)
                    val tintRatio = tintPercent.coerceIn(0, 100) / 100f
                    val baseTint = if (activated) Color.WHITE else Color.BLACK
                    val tintAmount = if (activated) maxOf(0.45f, tintRatio * 0.25f) else tintRatio * 0.25f
                    val exposure = if (activated) 1f else (1f - tintRatio * 0.22f).coerceIn(0.65f, 1f)
                    val effectiveBlur = 1.5f + (blurDp / 24f).coerceIn(0f, 2f) * 1.0f
                    val effectiveRefraction = style.refraction.coerceAtLeast(0.1f) * 10f
                    val effectiveRim = (0.5f + style.rim * 0.7f)
                    if (liveShader != null && !WallpaperGlass.isAvailable()) {
                        drawLiveWallpaperBlur(canvas, radius, (blurDp * 0.6f).coerceAtLeast(4f) * density)
                    }
                    renderer.draw(
                        canvas = canvas,
                        path = circlePath,
                        key = "shortcut_${bounds.width()}x${bounds.height()}",
                        image = glassShader,
                        alpha = (opacity * 255).roundToInt().coerceIn(0, 255),
                        tint = baseTint,
                        tintAmount = tintAmount,
                        rim = effectiveRim,
                        refraction = effectiveRefraction,
                        blur = effectiveBlur,
                        exposure = exposure
                    )
                    return
                }
            }

            if (liveShader != null) {
                if (!WallpaperGlass.isAvailable()) {
                    drawLiveWallpaperBlur(canvas, radius, (blurDp * 1.6f).coerceAtLeast(12f) * density)
                }
                circlePath.reset()
                circlePath.addOval(circleRect, Path.Direction.CW)
                backdropPaint.shader = liveShader
                backdropPaint.alpha = currentAlpha
                canvas.drawPath(circlePath, backdropPaint)
                backdropPaint.shader = null
                if (Color.alpha(fillColor) > 0) {
                    fillPaint.color = fillColor
                    canvas.drawCircle(cx, cy, radius, fillPaint)
                }
                return
            }

            val frostedStyle = style.copy(outlineWidth = 0f, outlineOpacity = 0f)
            val frostedBlurDp = (blurDp * 1.6f).coerceAtLeast(12f)
            if (WallpaperGlass.draw(
                    host = host,
                    canvas = canvas,
                    rect = circleRect,
                    corner = radius,
                    bottomCorner = radius,
                    blurRadius = frostedBlurDp * density,
                    tintColor = fillColor,
                    alpha = opacity,
                    liquid = false,
                    style = frostedStyle
                )
            ) return

            drawLiveWallpaperBlur(
                canvas,
                radius,
                (if (liquid) (blurDp * 0.6f).coerceAtLeast(4f) else blurDp.toFloat()) * density
            )

            if (Color.alpha(fillColor) > 0) {
                fillPaint.color = fillColor
                canvas.drawCircle(cx, cy, radius, fillPaint)
            }
        }

        private fun drawLiveWallpaperBlur(canvas: Canvas, radius: Float, blurPx: Float) {
            val blurRadius = blurPx.roundToInt()
            if (blurRadius <= 0) return
            val blur = blurDrawable ?: (host.callMethodSilently("getViewRootImpl")
                ?.callMethodSilently("createBackgroundBlurDrawable") as? Drawable)
                ?.also { blurDrawable = it }
            if (blur != null) {
                blur.bounds = bounds
                blur.callMethodSilently("setCornerRadius", radius)
                blur.callMethodSilently("setBlurRadius", blurRadius)
                blur.callMethodSilently("setColor", Color.TRANSPARENT)
                blur.alpha = currentAlpha
                blur.draw(canvas)
            }
        }

        override fun setAlpha(alpha: Int) {
            currentAlpha = alpha
            original?.alpha = alpha
            invalidateSelf()
        }

        override fun setColorFilter(colorFilter: ColorFilter?) {
            fillPaint.colorFilter = colorFilter
            original?.colorFilter = colorFilter
            invalidateSelf()
        }

        @Deprecated("Deprecated in Java")
        override fun getOpacity(): Int = PixelFormat.TRANSLUCENT

        override fun onBoundsChange(bounds: Rect) {
            super.onBoundsChange(bounds)
            original?.bounds = bounds
            blurDrawable?.bounds = bounds
        }

        override fun isStateful(): Boolean = original?.isStateful == true

        override fun onStateChange(state: IntArray): Boolean {
            val changed = original?.setState(state) ?: false
            invalidateSelf()
            return changed || true
        }
    }

    companion object {
        private const val DEFAULT_BLUR = 24
        private const val DEFAULT_TINT = 35
    }
}
