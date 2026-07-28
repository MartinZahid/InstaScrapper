package com.example.igfollowers

import android.app.Application
import android.content.SharedPreferences

class App : Application() {
    companion object {
        lateinit var prefs: SharedPreferences
            private set
    }

    override fun onCreate() {
        super.onCreate()
        prefs = getSharedPreferences("crash_prefs", MODE_PRIVATE)

        val default = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            try {
                prefs.edit()
                    .putString("last_crash", "${throwable::class.java.name}: ${throwable.message ?: "?"}")
                    .commit()
            } catch (_: Throwable) {
            }
            default?.uncaughtException(thread, throwable)
        }
    }
}
