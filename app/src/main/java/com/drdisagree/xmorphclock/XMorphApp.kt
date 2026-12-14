package com.drdisagree.xmorphclock

import android.app.Application
import com.drdisagree.xmorphclock.data.source.XposedServiceSource
import com.drdisagree.xmorphclock.di.AppContainer
import com.drdisagree.xmorphclock.engine.FaceFont

object XMorphApp {

    lateinit var container: AppContainer
        private set

    fun isReady(): Boolean = ::container.isInitialized

    fun init(app: Application) {
        if (::container.isInitialized) return
        XposedServiceSource.init(app)
        FaceFont.init(app)
        FaceFont.warmUp()
        container = AppContainer(app)
    }
}
