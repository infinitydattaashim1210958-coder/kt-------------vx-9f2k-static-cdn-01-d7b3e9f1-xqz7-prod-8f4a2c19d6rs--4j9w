package com.chethan616.clearpdf

import android.app.Application
import com.chethan616.clearpdf.engine.Engine
import kotlinx.coroutines.Deferred

class ArtefactApplication : Application() {
    /** The engine, loaded once per process on a background thread and shared by the activities. */
    val engine: Deferred<Result<Engine>> get() = ArtefactHost.engine(this)

    override fun onCreate() {
        super.onCreate()
        ArtefactHost.init(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        ArtefactHost.onTrimMemory(level)
    }
}
