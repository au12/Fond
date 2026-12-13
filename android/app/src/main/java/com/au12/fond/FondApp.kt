package com.au12.fond

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.au12.fond.data.Api
import com.au12.fond.data.CookProgress
import com.au12.fond.data.Core
import com.au12.fond.data.Session
import com.au12.fond.data.Store
import com.au12.fond.data.Timers
import com.au12.fond.data.Updater
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Everything the app shares, made once. */
class FondApp : Application(), SingletonImageLoader.Factory {
    lateinit var http: OkHttpClient
    lateinit var store: Store
    lateinit var timers: Timers
    lateinit var cook: CookProgress
    lateinit var updater: Updater

    override fun onCreate() {
        super.onCreate()
        instance = this
        http = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
        val session = Session(this)
        val core = Core { assets.open("core.js").bufferedReader().use { it.readText() } }
        store = Store(this, session, Api(session, http), core)
        store.restoreRules()
        timers = Timers(this)
        cook = CookProgress(this)
        updater = Updater(this, http)
        Timers.channel(this)
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                store.foreground = true
            }

            override fun onStop(owner: LifecycleOwner) {
                store.foreground = false
            }
        })
    }

    /** Recipe photos: a memory cache for scrolling and 250 MB on disk, so the library works offline. */
    override fun newImageLoader(context: PlatformContext): ImageLoader = ImageLoader.Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = { http })) }
        .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.2).build() }
        .diskCache { DiskCache.Builder().directory(cacheDir.resolve("images")).maxSizeBytes(250L * 1024 * 1024).build() }
        .crossfade(180)
        .build()

    companion object {
        lateinit var instance: FondApp
            private set
    }
}
