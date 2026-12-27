package com.example

import android.app.Application
import com.example.guard.Access

// Every start of Kavach comes through here, also when Android starts only a guard and nobody
// opened the app.
class KavachApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        runCatching { Access.begin(this) }
        runCatching { com.example.guard.FileGuard.sync(this) }
    }
}
