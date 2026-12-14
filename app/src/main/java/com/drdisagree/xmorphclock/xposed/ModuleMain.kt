package com.drdisagree.xmorphclock.xposed

import com.drdisagree.xmorphclock.xposed.home.HomeClockContract
import com.drdisagree.xmorphclock.xposed.hook.HookEnv
import com.drdisagree.xmorphclock.xposed.launcher.LauncherModule
import com.drdisagree.xmorphclock.xposed.systemui.SystemUiModule
import io.github.libxposed.api.XposedModule
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam
import io.github.libxposed.api.XposedModuleInterface.PackageReadyParam

object XMorphHookEntry {

    private var processName: String? = null

    fun onModuleLoaded(param: ModuleLoadedParam) {
        processName = param.processName
    }

    fun onPackageReady(module: XposedModule, param: PackageReadyParam) {
        if (!param.isFirstPackage) return
        val packageName = param.packageName
        if (processName != null && processName != packageName) return
        when (packageName) {
            SystemUiModule.PACKAGE -> {
                HookEnv.init(module, param.classLoader)
                SystemUiModule.start()
            }

            in HomeClockContract.LAUNCHERS -> {
                HookEnv.init(module, param.classLoader)
                LauncherModule.start()
            }
        }
    }
}
