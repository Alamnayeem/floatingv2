package com.floatingfriends

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate
import com.floatingfriends.animation.AnimationFactory
import com.floatingfriends.data.CharacterRepository
import com.floatingfriends.data.PackInstaller
import com.floatingfriends.net.BackendApi
import com.floatingfriends.settings.AppSettings

class FloatingFriendsApp : Application() {

    lateinit var settings: AppSettings
        private set
    lateinit var repository: CharacterRepository
        private set
    lateinit var packInstaller: PackInstaller
        private set
    lateinit var animationFactory: AnimationFactory
        private set
    lateinit var api: BackendApi
        private set

    override fun onCreate() {
        super.onCreate()
        settings = AppSettings(this)
        repository = CharacterRepository(this, settings)
        packInstaller = PackInstaller(this, repository)
        animationFactory = AnimationFactory(this)
        api = BackendApi(settings)
        AppCompatDelegate.setDefaultNightMode(
            when (settings.themeMode) {
                1 -> AppCompatDelegate.MODE_NIGHT_NO
                2 -> AppCompatDelegate.MODE_NIGHT_YES
                else -> AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM
            }
        )
    }
}
