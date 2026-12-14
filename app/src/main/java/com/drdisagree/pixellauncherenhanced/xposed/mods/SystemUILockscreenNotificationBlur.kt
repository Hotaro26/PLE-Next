package com.drdisagree.pixellauncherenhanced.xposed.mods

import android.content.Context
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.os.Build
import android.view.View
import android.view.ViewParent
import androidx.core.graphics.ColorUtils
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_NOTIF_BACKGROUND
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_NOTIF_BLUR_INTENSITY
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_NOTIF_BLUR_TINT
import com.drdisagree.pixellauncherenhanced.data.common.Constants.LOCKSCREEN_NOTIF_GLASS_TINT
import com.drdisagree.pixellauncherenhanced.data.common.PanelBackground
import com.drdisagree.pixellauncherenhanced.data.glass.GlassStyle
import com.drdisagree.pixellauncherenhanced.data.glass.GlassTarget
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.WallpaperGlass
import com.drdisagree.pixellauncherenhanced.xposed.core.LoadedPackage
import com.drdisagree.pixellauncherenhanced.xposed.core.ModPack
import com.drdisagree.pixellauncherenhanced.xposed.hook.findClass
import com.drdisagree.pixellauncherenhanced.xposed.hook.hookConstructor
import com.drdisagree.pixellauncherenhanced.xposed.hook.hookMethod
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.BatterySaverHelper
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.LockscreenBackdrop
import com.drdisagree.pixellauncherenhanced.xposed.prefs.XPrefs.Xprefs
import com.drdisagree.pixellauncherenhanced.xposed.reflection.callMethodSilently
import com.drdisagree.pixellauncherenhanced.xposed.reflection.getFieldSilently
import com.drdisagree.xmorphclock.engine.render.TextGlassRenderer
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToInt

class SystemUILockscreenNotificationBlur(context: Context) : ModPack(context) {

    private var enabled = false
    private var liquid = false
    private var blurIntensity = DEFAULT_INTENSITY
    private var tintPercent = DEFAULT_TINT
    private var style = GlassStyle.DEFAULT
    private var batterySaver = BatterySaverHelper.Config()

    @Volatile
    private var statusBarState = -1

    @Volatile
    private var dozeAmount = 0f

    private val bgViews: MutableSet<View> = Collections.newSetFromMap(WeakHashMap())
    private val blurDrawables: MutableMap<View, Drawable> = Collections.synchronizedMap(WeakHashMap())
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val backdropPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val cardRect = RectF()
    private val cardPath = Path()
    private val fallbackRadii = FloatArray(8)
    private var textGlassRenderer: TextGlassRenderer? = null

    private val rowClass: Class<*>? by lazy {
        findClass("com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", suppressError = true)
    }

    override fun updatePrefs(vararg key: String) {
        Xprefs.apply {
            val background = PanelBackground.supported(getString(LOCKSCREEN_NOTIF_BACKGROUND, PanelBackground.OFF))
            enabled = background != PanelBackground.OFF
            liquid = background == PanelBackground.LIQUID
            blurIntensity = getSliderInt(LOCKSCREEN_NOTIF_BLUR_INTENSITY, DEFAULT_INTENSITY)
            tintPercent = if (liquid) {
                getSliderInt(LOCKSCREEN_NOTIF_GLASS_TINT, DEFAULT_TINT)
            } else {
                getSliderInt(LOCKSCREEN_NOTIF_BLUR_TINT, 35)
            }
            style = GlassTarget.LOCKSCREEN_NOTIFICATION.readStyle(this::getSliderInt, this::getInt)
            batterySaver = BatterySaverHelper.readConfig(this)
        }
        invalidateAll()
    }

    private fun invalidateAll() {
        WallpaperGlass.onOffsetsChanged()
        bgViews.toList().forEach { view ->
            view.post { view.invalidate() }
        }
    }

    override fun handleLoadPackage(loadedPackage: LoadedPackage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return

        val stateControllerClass = findClass(
            "com.android.systemui.statusbar.StatusBarStateControllerImpl",
            suppressError = true
        )

        stateControllerClass
            ?.hookConstructor()
            ?.suppressError()
            ?.runAfter { param ->
                (param.thisObject.getFieldSilently("mState") as? Int)?.let { statusBarState = it }
                (param.thisObject.getFieldSilently("mDozeAmount") as? Float)?.let { dozeAmount = it }
            }

        stateControllerClass
            ?.hookMethod("setState")
            ?.suppressError()
            ?.runAfter { param ->
                val next = (param.args.getOrNull(0) as? Int)
                    ?: (param.thisObject.getFieldSilently("mState") as? Int)
                    ?: return@runAfter
                if (statusBarState != next) {
                    statusBarState = next
                    invalidateAll()
                }
            }

        stateControllerClass
            ?.hookMethod("setDozeAmount")
            ?.suppressError()
            ?.runAfter { param ->
                val next = (param.args.getOrNull(0) as? Float)
                    ?: (param.thisObject.getFieldSilently("mDozeAmount") as? Float)
                    ?: return@runAfter
                if (dozeAmount != next) {
                    dozeAmount = next
                    invalidateAll()
                }
            }

        val notifBgClass = findClass(
            "com.android.systemui.statusbar.notification.row.NotificationBackgroundView",
            suppressError = true
        ) ?: return

        notifBgClass
            .hookMethod("onDraw")
            .parameters(Canvas::class.java)
            .suppressError()
            .runBefore { param ->
                val view = param.thisObject as? View ?: return@runBefore
                bgViews.add(view)
                if (!enabled || !view.isAttachedToWindow) return@runBefore
                if (!view.isOnLockscreenOnly()) return@runBefore

                val opacity = (1f - dozeAmount).coerceIn(0f, 1f)
                if (opacity <= 0.05f) return@runBefore

                val canvas = param.args.getOrNull(0) as? Canvas ?: return@runBefore
                if (drawNotificationBlur(view, canvas, opacity)) {
                    param.result = null
                }
            }
    }

    private fun View.isOnLockscreenOnly(): Boolean {
        if (statusBarState != -1 && statusBarState != STATUS_BAR_STATE_KEYGUARD) return false
        var current: ViewParent? = parent
        while (current is View) {
            if (rowClass?.isInstance(current) == true ||
                current.javaClass.name.endsWith(".ExpandableNotificationRow")
            ) {
                val onKeyguard = (current.getFieldSilently("mOnKeyguard") as? Boolean)
                    ?: (current.callMethodSilently("isOnKeyguard") as? Boolean)
                    ?: false
                return onKeyguard || statusBarState == STATUS_BAR_STATE_KEYGUARD
            }
            current = current.parent
        }
        return statusBarState == STATUS_BAR_STATE_KEYGUARD
    }

    private fun findNotificationRow(view: View): View {
        var current: ViewParent? = view.parent
        while (current is View) {
            if (rowClass?.isInstance(current) == true ||
                current.javaClass.name.endsWith(".ExpandableNotificationRow")
            ) {
                return current
            }
            current = current.parent
        }
        return view
    }

    private fun drawNotificationBlur(view: View, canvas: Canvas, opacity: Float): Boolean {
        val mBackground = view.getFieldSilently("mBackground") as? Drawable ?: return false
        val bgAlpha = mBackground.alpha / 255f
        val effectiveAlpha = (opacity * bgAlpha).coerceIn(0f, 1f)
        if (effectiveAlpha <= 0.02f) return false

        val clipTop = ((view.getFieldSilently("mClipTopAmount") as? Int) ?: 0).coerceAtLeast(0).toFloat()
        val clipBottom = ((view.getFieldSilently("mClipBottomAmount") as? Int) ?: 0).coerceAtLeast(0).toFloat()
        val actualHeight = ((view.getFieldSilently("mActualHeight") as? Int) ?: view.height)
            .takeIf { it > 0 } ?: view.height
        val actualWidth = ((view.getFieldSilently("mActualWidth") as? Int) ?: view.width)
            .takeIf { it > 0 } ?: view.width

        val bottom = (actualHeight - clipBottom).coerceAtLeast(clipTop)
        cardRect.set(0f, clipTop, actualWidth.toFloat(), bottom)
        if (cardRect.width() <= 0f || cardRect.height() <= 0f) return false

        val radii = (view.getFieldSilently("mCornerRadii") as? FloatArray)?.takeIf { it.size == 8 }
            ?: fallbackRadii.apply {
                val defaultCorner = 24f * view.resources.displayMetrics.density
                fill(defaultCorner)
            }

        val density = view.resources.displayMetrics.density
        if (batterySaver.enabled && batterySaver.lockscreenNotif) {
            BatterySaverHelper.drawStaticRect(
                canvas, cardRect, 24f * density, radii, fillPaint, cardPath,
                view.context, batterySaver, effectiveAlpha
            )
            return true
        }

        val isNight = (view.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val tintColorField = (view.getFieldSilently("mTintColor") as? Int) ?: 0
        val tintAlpha = (tintPercent.coerceIn(0, 100) * 255 / 100)
        val baseTint = when {
            tintColorField != 0 -> tintColorField
            isNight -> Color.BLACK
            else -> Color.WHITE
        }
        val finalTint = if (tintAlpha > 0) {
            val scaledAlpha = if (liquid) tintAlpha * 0.22f else tintAlpha.toFloat()
            ColorUtils.setAlphaComponent(baseTint, (scaledAlpha * effectiveAlpha).roundToInt().coerceIn(0, 255))
        } else {
            Color.TRANSPARENT
        }

        val effectiveStyle = if (liquid) {
            style
        } else {
            style.copy(outlineWidth = 0f, outlineOpacity = 0f)
        }

        val frostedBlurDp = 12f + (blurIntensity.coerceIn(0, 100) / 100f) * 48f
        val effectiveBlurDp = if (liquid) (blurIntensity.coerceIn(0, 100) / 100f) * 26f else frostedBlurDp
        val liveShader = LockscreenBackdrop.shaderFor(
            host = view,
            skipView = findNotificationRow(view),
            bounds = cardRect,
            blurDp = effectiveBlurDp,
            liquid = liquid,
            stateExtra = style.saturation.roundToInt()
        )

        if (liquid && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val intensity = blurIntensity.coerceIn(0, 100) / 100f
            val glassShader = liveShader ?: WallpaperGlass.clockGlassShader(view, (intensity * 26f) * density)
            if (glassShader != null) {
                if (liveShader != null && !WallpaperGlass.isAvailable()) {
                    drawLiveWallpaperBlur(view, canvas, radii, (frostedBlurDp * 0.6f).coerceAtLeast(4f) * density, effectiveAlpha)
                }
                val renderer = textGlassRenderer ?: TextGlassRenderer().also { textGlassRenderer = it }
                cardPath.reset()
                cardPath.addRoundRect(cardRect, radii, Path.Direction.CW)
                val key = "notif_${radii[0].roundToInt()}_${radii[4].roundToInt()}"
                val tintRatio = tintPercent.coerceIn(0, 100) / 100f
                val glassTint = if (tintColorField != 0 && isNight) tintColorField else Color.BLACK
                val tintAmount = tintRatio * 0.25f
                val exposure = (1f - tintRatio * 0.22f).coerceIn(0.65f, 1f)
                val effectiveBlur = 1.5f + intensity * 1.2f
                val effectiveRefraction = style.refraction.coerceAtLeast(0.1f) * 10f
                val effectiveRim = 0.5f + style.rim * 0.7f
                renderer.draw(
                    canvas = canvas,
                    path = cardPath,
                    key = key,
                    image = glassShader,
                    alpha = (effectiveAlpha * 255).roundToInt().coerceIn(0, 255),
                    tint = glassTint,
                    tintAmount = tintAmount,
                    rim = effectiveRim,
                    refraction = effectiveRefraction,
                    blur = effectiveBlur,
                    exposure = exposure
                )
                return true
            }
        }

        if (liveShader != null) {
            if (!WallpaperGlass.isAvailable()) {
                drawLiveWallpaperBlur(view, canvas, radii, frostedBlurDp * density, effectiveAlpha)
            }
            cardPath.reset()
            cardPath.addRoundRect(cardRect, radii, Path.Direction.CW)
            backdropPaint.shader = liveShader
            backdropPaint.alpha = (effectiveAlpha * 255).roundToInt().coerceIn(0, 255)
            canvas.drawPath(cardPath, backdropPaint)
            backdropPaint.shader = null
            if (Color.alpha(finalTint) > 0) {
                fillPaint.color = finalTint
                canvas.drawPath(cardPath, fillPaint)
            }
            return true
        }

        if (WallpaperGlass.draw(
                host = view,
                canvas = canvas,
                rect = cardRect,
                corner = radii[0],
                bottomCorner = radii[4],
                blurRadius = frostedBlurDp * density,
                tintColor = finalTint,
                alpha = effectiveAlpha,
                liquid = liquid,
                style = effectiveStyle,
                cornerRadii = radii
            )
        ) {
            return true
        }

        val fallbackBlurDp = if (liquid) (frostedBlurDp * 0.6f).coerceAtLeast(4f) else frostedBlurDp
        drawLiveWallpaperBlur(view, canvas, radii, fallbackBlurDp * density, effectiveAlpha)

        if (Color.alpha(finalTint) > 0) {
            cardPath.reset()
            cardPath.addRoundRect(cardRect, radii, Path.Direction.CW)
            fillPaint.color = finalTint
            canvas.drawPath(cardPath, fillPaint)
        }

        return true
    }

    private fun drawLiveWallpaperBlur(
        view: View,
        canvas: Canvas,
        radii: FloatArray,
        blurPx: Float,
        effectiveAlpha: Float
    ) {
        val blurRadius = blurPx.roundToInt()
        if (blurRadius <= 0) return
        val blur = blurDrawables[view] ?: (view.callMethodSilently("getViewRootImpl")
            ?.callMethodSilently("createBackgroundBlurDrawable") as? Drawable)
            ?.also { blurDrawables[view] = it }
        if (blur != null) {
            blur.setBounds(
                cardRect.left.roundToInt(),
                cardRect.top.roundToInt(),
                cardRect.right.roundToInt(),
                cardRect.bottom.roundToInt()
            )
            blur.callMethodSilently("setCornerRadius", radii[0], radii[2], radii[6], radii[4])
            blur.callMethodSilently("setBlurRadius", blurRadius)
            blur.callMethodSilently("setColor", Color.TRANSPARENT)
            blur.alpha = (effectiveAlpha * 255).roundToInt().coerceIn(0, 255)
            blur.draw(canvas)
        }
    }

    companion object {
        private const val STATUS_BAR_STATE_KEYGUARD = 1
        private const val DEFAULT_INTENSITY = 25
        private const val DEFAULT_TINT = 20
    }
}
