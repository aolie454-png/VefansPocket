package com.vefans.pocket

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import com.vefans.pocket.data.local.AppPreferences
import com.vefans.pocket.data.network.MirrorAwareCookieJar
import com.vefans.pocket.data.network.MirrorManager
import com.vefans.pocket.data.network.VefansHttpClient
import com.vefans.pocket.data.repository.VefansRepository

class VefansApp : Application(), ImageLoaderFactory {

    lateinit var preferences: AppPreferences
        private set
    lateinit var mirrorManager: MirrorManager
        private set
    lateinit var cookieJar: MirrorAwareCookieJar
        private set
    lateinit var httpClient: VefansHttpClient
        private set
    lateinit var repository: VefansRepository
        private set

    override fun onCreate() {
        super.onCreate()
        preferences = AppPreferences(this)
        mirrorManager = MirrorManager(preferences)
        cookieJar = MirrorAwareCookieJar(this, mirrorManager)
        httpClient = VefansHttpClient(this, mirrorManager, cookieJar)
        repository = VefansRepository(this, httpClient, preferences)
    }

    override fun newImageLoader(): ImageLoader = httpClient.imageLoader
}
