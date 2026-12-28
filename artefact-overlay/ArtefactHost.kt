package com.chethan616.clearpdf

import android.app.Application
import android.content.ComponentCallbacks2
import com.chethan616.clearpdf.engine.Engine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async

/**
 * Process-wide holder for Artefact's native Rust engine (`libartefact.so`).
 * Works identically whether hosted by [ArtefactApplication] or by Swadhyay's [Application].
 */
object ArtefactHost {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var engineDeferred: Deferred<Result<Engine>>? = null

    @Volatile
    private var initialized = false

    fun init(application: Application) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    CrashReport.install(application)
                    initText(application)
                    com.chethan616.clearpdf.ui.theme.AppFont.load(application)
                    initialized = true
                }
            }
        }
    }

    fun engine(application: Application): Deferred<Result<Engine>> {
        init(application)
        return engineDeferred ?: synchronized(this) {
            engineDeferred ?: scope.async { runCatching { Engine.open() } }.also {
                engineDeferred = it
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun onTrimMemory(level: Int) {
        val deferred = engineDeferred ?: return
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW && deferred.isCompleted) {
            deferred.getCompleted().getOrNull()?.trimMemory()
        }
    }
}
