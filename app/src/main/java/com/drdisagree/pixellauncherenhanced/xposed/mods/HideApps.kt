package com.drdisagree.pixellauncherenhanced.xposed.mods

import com.drdisagree.pixellauncherenhanced.xposed.utils.DebugRecorder
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.view.View
import android.widget.TextView
import com.drdisagree.pixellauncherenhanced.data.common.Constants.APP_BLOCK_LIST
import com.drdisagree.pixellauncherenhanced.data.common.Constants.HIDE_APPS_FROM_APP_DRAWER
import com.drdisagree.pixellauncherenhanced.data.common.Constants.SEARCH_HIDDEN_APPS
import com.drdisagree.pixellauncherenhanced.xposed.core.ModPack
import com.drdisagree.pixellauncherenhanced.xposed.mods.LauncherUtils.Companion.reloadLauncher
import com.drdisagree.pixellauncherenhanced.xposed.hook.createInstance
import com.drdisagree.pixellauncherenhanced.xposed.hook.findClass
import com.drdisagree.pixellauncherenhanced.xposed.reflection.callMethod
import com.drdisagree.pixellauncherenhanced.xposed.reflection.callMethodSilently
import com.drdisagree.pixellauncherenhanced.xposed.reflection.callStaticMethodSilently
import com.drdisagree.pixellauncherenhanced.xposed.reflection.getExtraFieldSilently
import com.drdisagree.pixellauncherenhanced.xposed.reflection.getField
import com.drdisagree.pixellauncherenhanced.xposed.reflection.getFieldSilently
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.hasMethod
import com.drdisagree.pixellauncherenhanced.xposed.mods.toolkit.log
import com.drdisagree.pixellauncherenhanced.xposed.hook.hookConstructor
import com.drdisagree.pixellauncherenhanced.xposed.hook.hookMethod
import com.drdisagree.pixellauncherenhanced.xposed.hook.runAfter
import com.drdisagree.pixellauncherenhanced.xposed.reflection.setExtraField
import com.drdisagree.pixellauncherenhanced.xposed.reflection.setField
import com.drdisagree.pixellauncherenhanced.xposed.reflection.setFieldSilently
import com.drdisagree.pixellauncherenhanced.xposed.prefs.XPrefs.Xprefs
import com.drdisagree.pixellauncherenhanced.xposed.hook.HookParam
import com.drdisagree.pixellauncherenhanced.xposed.core.LoadedPackage
import java.lang.reflect.Modifier
import java.util.Arrays
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap
import java.util.function.Predicate

class HideApps(context: Context) : ModPack(context) {

    private var searchHiddenApps: Boolean = false
    private val syntheticAppCache = ConcurrentHashMap<ComponentName, Any>()
    @Volatile private var allAppsStoreSample: Any? = null

    companion object {
        private const val ORIGINAL_ITEM_FILTER = "pleOriginalItemFilter"
        private val NO_FILTER = Any()
        private var appBlockList: Set<String> = mutableSetOf()

        fun isHidden(packageName: String?): Boolean =
            !(packageName.isNullOrEmpty() || SHOULD_UNHIDE_ALL_APPS) && appBlockList.contains(packageName)

        var HIDE_APPS_ENABLED = false
        var REVEAL_HIDDEN_APPS = false
        val SHOULD_UNHIDE_ALL_APPS: Boolean
            get() = !HIDE_APPS_ENABLED || REVEAL_HIDDEN_APPS
        private var activityAllAppsContainerViewInstance: Any? = null
        private var hotseatPredictionControllerInstance: Any? = null
        private var hybridHotseatOrganizerClassInstance: Any? = null
        private var predictionRowViewInstance: Any? = null
        private val hookedModelUpdateTaskClasses =
            Collections.synchronizedSet(mutableSetOf<String>())

        fun updateLauncherIcons(context: Context) {
            activityAllAppsContainerViewInstance.callMethod("onAppsUpdated")
            hotseatPredictionControllerInstance.callMethodSilently("fillGapsWithPrediction", true)
            hybridHotseatOrganizerClassInstance.callMethodSilently("fillGapsWithPrediction", true)
            predictionRowViewInstance.callMethod("applyPredictionApps")
            reloadLauncher(context)
        }
    }

    override fun updatePrefs(vararg key: String) {
        Xprefs.apply {
            appBlockList = getStringSet(APP_BLOCK_LIST, emptySet())!!
            searchHiddenApps = getBoolean(SEARCH_HIDDEN_APPS, false)
            HIDE_APPS_ENABLED = getBoolean(HIDE_APPS_FROM_APP_DRAWER, false)
        }

        when (key.firstOrNull()) {
            HIDE_APPS_FROM_APP_DRAWER -> {
                REVEAL_HIDDEN_APPS = false
                updateLauncherIcons(mContext)
            }

            APP_BLOCK_LIST -> updateLauncherIcons(mContext)
        }
    }

    override fun handleLoadPackage(loadedPackage: LoadedPackage) {
        val activityAllAppsContainerViewClass =
            findClass("com.android.launcher3.allapps.ActivityAllAppsContainerView")
        val hotseatPredictionControllerClass =
            findClass("com.android.launcher3.hybridhotseat.HotseatPredictionController")
        val hybridHotseatOrganizerClass = findClass(
            "com.android.launcher3.util.HybridHotseatOrganizer",
            suppressError = true
        )
        val predictionRowViewClass =
            findClass("com.android.launcher3.appprediction.PredictionRowView")
        val defaultAppSearchAlgorithmClass = findClass(
            "com.android.launcher3.allapps.DefaultAppSearchAlgorithm",
            "com.android.launcher3.allapps.search.DefaultAppSearchAlgorithm"
        )
        val quickstepLauncherClass =
            findClass("com.android.launcher3.uioverrides.QuickstepLauncher")
        val alphabeticalAppsListClass =
            findClass("com.android.launcher3.allapps.AlphabeticalAppsList")
        val allAppsStoreClass = findClass("com.android.launcher3.allapps.AllAppsStore")
        val appInfoClass = findClass("com.android.launcher3.model.data.AppInfo")
        val allAppsListClass = findClass("com.android.launcher3.model.AllAppsList")
        val launcherModelClass = findClass("com.android.launcher3.LauncherModel")

        activityAllAppsContainerViewClass
            .hookConstructor()
            .runAfter { param -> activityAllAppsContainerViewInstance = param.thisObject }

        DebugRecorder.registerHealth("Hotseat predictions captured") {
            if (!HIDE_APPS_ENABLED) null else hotseatPredictionControllerInstance != null
        }

        hotseatPredictionControllerClass
            .hookConstructor()
            .capability("Hotseat predictions")
            .runAfter { param -> hotseatPredictionControllerInstance = param.thisObject }

        hybridHotseatOrganizerClass
            .hookConstructor()
            .capability("Hotseat organizer")
            .runAfter { param -> hybridHotseatOrganizerClassInstance = param.thisObject }

        predictionRowViewClass
            .hookConstructor()
            .runAfter { param -> predictionRowViewInstance = param.thisObject }

        quickstepLauncherClass
            .hookMethod("onCreate")
            .capability("Hotseat predictions,Hotseat organizer")
            .runAfter { param ->
                hotseatPredictionControllerInstance =
                    param.thisObject.getField("mHotseatPredictionController")
                hybridHotseatOrganizerClassInstance =
                    hotseatPredictionControllerInstance.getFieldSilently("mHotseatOrganizer")
            }

        allAppsStoreClass
            .hookMethod("setApps")
            .suppressError()
            .runAfter { param ->
                syntheticAppCache.clear()
                val apps = param.args[0]

                if (apps != null) {
                    (apps as? Array<*>)?.firstOrNull()?.let { allAppsStoreSample = it }
                    param.thisObject.setExtraField("mAppsBackup", apps)
                }
            }

        val searchTargetClass = findClass("android.app.search.SearchTarget", suppressError = true)
        val searchResultIconClass = findClass(
            "com.google.android.apps.nexuslauncher.allapps.SearchResultIcon",
            suppressError = true
        )
        searchResultIconClass?.declaredMethods
            ?.filter { method ->
                method.parameterTypes.any { p ->
                    (searchTargetClass != null && p == searchTargetClass) ||
                        p.name.contains("SearchTarget", ignoreCase = true) ||
                        p.declaredFields.any { f -> searchTargetClass != null && f.type == searchTargetClass }
                }
            }
            ?.forEach { method ->
                method.runAfter { param ->
                    val btv = param.thisObject as? TextView ?: return@runAfter
                    val hasIcon = btv.compoundDrawablesRelative.getOrNull(1) != null ||
                        btv.compoundDrawables.getOrNull(1) != null
                    if (hasIcon && !btv.text.isNullOrEmpty()) return@runAfter

                    val target = param.args.firstNotNullOfOrNull { arg ->
                        when {
                            arg == null -> null
                            searchTargetClass != null && searchTargetClass.isInstance(arg) -> arg
                            else -> arg.javaClass.declaredFields.firstNotNullOfOrNull { f ->
                                if (searchTargetClass != null && f.type == searchTargetClass) {
                                    runCatching { f.isAccessible = true; f.get(arg) }.getOrNull()
                                } else null
                            }
                        }
                    } ?: return@runAfter

                    val resultType = target.callMethodSilently("getResultType") as? Int ?: return@runAfter
                    if (resultType != 1) return@runAfter
                    val pkg = target.callMethodSilently("getPackageName") as? String ?: return@runAfter
                    if (!searchHiddenApps && pkg.matchesBlocklist()) return@runAfter
                    val user = target.callMethodSilently("getUserHandle") as? UserHandle ?: Process.myUserHandle()
                    val componentName = mContext.packageManager.getLaunchIntentForPackage(pkg)?.component
                        ?: return@runAfter

                    val info = syntheticAppCache.getOrPut(componentName) {
                        buildSyntheticAppInfo(appInfoClass!!, componentName, user, allAppsStoreSample)
                            ?: return@runAfter
                    }
                    btv.callMethodSilently("applyFromApplicationInfo", info)
                    btv.visibility = View.VISIBLE
                }
            }

        allAppsStoreClass?.declaredMethods
            ?.filter { method -> method.returnType == appInfoClass }
            ?.forEach { method ->
                method.runAfter { param ->
                    if (param.result != null) return@runAfter
                    val arg0 = param.args.getOrNull(0) ?: return@runAfter
                    val componentName = arg0 as? ComponentName
                        ?: (arg0.getFieldSilently("componentName") as? ComponentName)
                        ?: return@runAfter
                    if (!searchHiddenApps && componentName.matchesBlocklist()) return@runAfter
                    val user = (param.args.getOrNull(1) as? UserHandle)
                        ?: (arg0.getFieldSilently("user") as? UserHandle)
                        ?: Process.myUserHandle()
                    val sample = (param.thisObject.getFieldSilently("mApps") as? Array<*>)?.firstOrNull()
                        ?: (param.thisObject.getExtraFieldSilently("mAppsBackup") as? Array<*>)?.firstOrNull()
                    param.result = syntheticAppCache.getOrPut(componentName) {
                        buildSyntheticAppInfo(appInfoClass!!, componentName, user, sample) ?: return@runAfter
                    }
                }
            }

        @Suppress("UNCHECKED_CAST")
        Arrays::class.java
            .hookMethod("binarySearch")
            .parameters(
                Array<Any?>::class.java,
                Any::class.java,
                Comparator::class.java,
            )
            .runBefore { param ->
                val mApps = param.args[0] as? Array<*> ?: return@runBefore

                if (!mApps
                        .javaClass
                        .componentType
                        ?.simpleName
                        .equals(appInfoClass!!.simpleName, ignoreCase = true)
                ) return@runBefore

                val appInfo = param.args[1]
                val comparator = param.args[2] as Comparator<Any?>
                val componentName = appInfo.getComponentName()

                val binarySearch = binarySearch(mApps, appInfo, comparator)

                if (binarySearch < 0 || (!searchHiddenApps && componentName.matchesBlocklist())) {
                    param.result = -1
                }
            }

        predictionRowViewClass
            .hookMethod("applyPredictionApps")
            .runBefore { param ->
                val mPredictedApps =
                    (param.thisObject.getField("mPredictedApps") as ArrayList<*>).toMutableList()

                val iterator = mPredictedApps.iterator()
                iterator.removeMatches()

                param.thisObject.setField("mPredictedApps", ArrayList(mPredictedApps))
            }

        if (hotseatPredictionControllerClass.hasMethod("fillGapsWithPrediction")) {
            hotseatPredictionControllerClass
                .hookMethod("fillGapsWithPrediction")
                .parameters(Boolean::class.java)
                .runBefore { param ->
                    val mPredictedItems =
                        (param.thisObject.getField("mPredictedItems") as List<*>).toMutableList()

                    val iterator = mPredictedItems.iterator()
                    iterator.removeMatches()
                }
        } else {
            hybridHotseatOrganizerClass
                .hookMethod("fillGapsWithPrediction")
                .parameters(Boolean::class.java)
                .runBefore { param ->
                    val mPredictedItems =
                        (param.thisObject.getField("predictedItems") as List<*>).toMutableList()

                    val iterator = mPredictedItems.iterator()
                    iterator.removeMatches()
                }
        }

        try {
            defaultAppSearchAlgorithmClass
                .hookMethod("getTitleMatchResult")
                .throwError()
                .runBefore { param ->
                    if (searchHiddenApps) return@runBefore

                    val index = if (param.args[0] is Context) 1 else 0
                    val apps = (param.args[index] as List<*>).toMutableList()

                    val iterator = apps.iterator()
                    iterator.removeMatches()

                    param.args[index] = ArrayList(apps)
                }
        } catch (_: Throwable) {
            // Method seems to be unused on newer versions of pixel launcher
            // But still hook it just in case

            fun removeAppResult(param: HookParam) {
                if (searchHiddenApps) return

                val appsIndex = param.args.indexOfFirst {
                    it::class.java.simpleName == allAppsListClass!!.simpleName
                }

                if (appsIndex < 0) return

                val apps = param.args[appsIndex]
                val data = apps.getField("data") as ArrayList<*>

                val iterator = data.iterator()
                iterator.removeMatches()

                apps.setField("data", ArrayList(data))
                param.args[appsIndex] = apps
            }

            val methodName = (defaultAppSearchAlgorithmClass!!.declaredMethods.toList()
                .union(defaultAppSearchAlgorithmClass.methods.toList()))
                .firstOrNull { method ->
                    Modifier.isStatic(method.modifiers) &&
                            method.parameterTypes.any { it == String::class.java } &&
                            method.parameterTypes.any { it.simpleName == allAppsListClass!!.simpleName } &&
                            method.parameterCount >= 2
                }?.name

            if (methodName != null) {
                defaultAppSearchAlgorithmClass
                    .hookMethod(methodName)
                    .runBefore { param ->
                        removeAppResult(param)
                    }
            } else {
                val baseModelUpdateTaskClass = findClass(
                    "com.android.launcher3.model.BaseModelUpdateTask",
                    suppressError = Build.VERSION.SDK_INT >= 36
                )

                launcherModelClass
                    .hookMethod("enqueueModelUpdateTask")
                    .runBefore { param ->
                        val modelUpdateTask = param.args[0]
                        val taskClass = modelUpdateTask::class.java

                        if (baseModelUpdateTaskClass != null &&
                            taskClass.simpleName != baseModelUpdateTaskClass.simpleName
                        ) return@runBefore

                        if (!hookedModelUpdateTaskClasses.add(taskClass.name)) return@runBefore

                        taskClass
                            .hookMethod("execute")
                            .runBefore { param2 ->
                                removeAppResult(param2)
                            }
                    }
            }
        }

        @Suppress("UNCHECKED_CAST")
        alphabeticalAppsListClass
            .hookMethod("onAppsUpdated")
            .runBefore { param ->
                if (SHOULD_UNHIDE_ALL_APPS || appBlockList.isEmpty()) return@runBefore
                val list = param.thisObject
                if (list.getFieldSilently("mAllAppsStore") == null) return@runBefore

                val original = list.getFieldSilently("mItemFilter") as? Predicate<Any?>
                val hiddenFilter = Predicate<Any?> { !it.getComponentName().matchesBlocklist() }

                param.setObjectExtra(ORIGINAL_ITEM_FILTER, original ?: NO_FILTER)
                list.setField("mItemFilter", original?.and(hiddenFilter) ?: hiddenFilter)
            }
            .runAfter { param ->
                val original = param.getObjectExtra(ORIGINAL_ITEM_FILTER)
                if (original != null) {
                    param.thisObject.setField("mItemFilter", original.takeIf { it !== NO_FILTER })
                }

                val mAdapterItems = param.thisObject.getField("mAdapterItems") as ArrayList<*>
                val visibleItems = mAdapterItems.filterNot {
                    it.getFieldSilently("itemInfo").getComponentName().matchesBlocklist()
                }

                if (visibleItems.size != mAdapterItems.size) {
                    param.thisObject.setField("mAdapterItems", ArrayList(visibleItems))
                }
            }
    }

    private fun buildSyntheticAppInfo(
        appInfoClass: Class<*>,
        componentName: ComponentName,
        user: UserHandle,
        sample: Any?
    ): Any? {
        val pm = mContext.packageManager
        val activityInfo = runCatching { pm.getActivityInfo(componentName, 0) }.getOrElse {
            log("HideApps syntheticAppInfo getActivityInfo failed for $componentName: ${it.message}")
            return null
        }
        val drawable = runCatching { activityInfo.loadIcon(pm) }.getOrNull() ?: return null
        val label = runCatching { activityInfo.loadLabel(pm) }.getOrNull() ?: componentName.packageName
        val bitmapInfo = createBitmapInfo(drawable) ?: run {
            log("HideApps syntheticAppInfo createBitmapInfo failed for $componentName")
            return null
        }

        val info = runCatching { appInfoClass.getDeclaredConstructor().newInstance() }.getOrNull()
            ?: sample?.let {
                runCatching { appInfoClass.getConstructor(appInfoClass).newInstance(it) }.getOrNull()
            }
            ?: run {
                log("HideApps syntheticAppInfo constructor failed for $componentName (sample=${sample != null})")
                return null
            }
        info.setFieldSilently("componentName", componentName)
        info.setFieldSilently("user", user)
        info.setFieldSilently("title", label)
        info.setFieldSilently("contentDescription", label)
        info.setFieldSilently("bitmap", bitmapInfo)
        info.setFieldSilently("itemType", 0)
        info.setFieldSilently("container", -104)
        info.setFieldSilently(
            "intent",
            Intent.makeMainActivity(componentName)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        )
        return info
    }

    private fun createBitmapInfo(drawable: Drawable): Any? {
        val factory = findClass($$"com.android.launcher3.icons.LauncherIcons$Companion", suppressError = true)
            .callStaticMethodSilently("obtain", mContext)
            ?: findClass("com.android.launcher3.icons.LauncherIcons", suppressError = true)
                .callStaticMethodSilently("obtain", mContext)
            ?: return null

        return try {
            val options = findClass($$"com.android.launcher3.icons.BaseIconFactory$IconOptions", suppressError = true)
                .createInstance()
            runCatching {
                if (options != null) {
                    factory.callMethod("createBadgedIconBitmap", drawable, options)
                } else {
                    factory.callMethod("createBadgedIconBitmap", drawable)
                }
            }.getOrNull()
        } finally {
            if (factory.hasMethod("recycle")) factory.callMethodSilently("recycle") else factory.callMethodSilently("close")
        }
    }

    private fun MutableIterator<Any?>.removeMatches() {
        while (hasNext()) {
            val itemInfo = next()
            val componentName = itemInfo.getComponentName()

            if (componentName.matchesBlocklist()) {
                remove()
            }
        }
    }

    private fun Any?.getComponentName(): ComponentName {
        if (this == null) return ComponentName("", "")

        return getFieldSilently("componentName") as? ComponentName
            ?: getFieldSilently("mComponentName") as? ComponentName
            ?: callMethod("getTargetComponent") as ComponentName
    }

    private fun ComponentName?.matchesBlocklist(): Boolean {
        return this?.packageName.matchesBlocklist()
    }

    private fun String?.matchesBlocklist(): Boolean {
        return !(isNullOrEmpty() || SHOULD_UNHIDE_ALL_APPS) && appBlockList.contains(this)
    }

    fun <T> binarySearch(
        array: Array<out T>,
        key: T,
        comparator: Comparator<in T>
    ): Int {
        var low = 0
        var high = array.size - 1

        while (low <= high) {
            val mid = (low + high) ushr 1
            val midVal = array[mid]
            val cmp = comparator.compare(midVal, key)

            when {
                cmp < 0 -> low = mid + 1
                cmp > 0 -> high = mid - 1
                else -> return mid
            }
        }

        return -(low + 1)
    }
}