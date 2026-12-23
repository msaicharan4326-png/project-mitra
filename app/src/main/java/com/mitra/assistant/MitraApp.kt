package com.mitra.assistant

import android.app.Application
import com.mitra.assistant.data.RuntimeState

class MitraApp : Application() {
    override fun onCreate() {
        super.onCreate()
        RuntimeState.init(this)
    }
}
