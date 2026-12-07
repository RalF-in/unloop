package com.unloop.app

import android.app.Application
import com.unloop.app.data.UnloopRepository
import com.unloop.app.engine.FocusLoopEngine
import com.unloop.app.engine.SilenceController

class UnloopApplication : Application() {

    lateinit var repository: UnloopRepository
        private set

    lateinit var silenceController: SilenceController
        private set

    lateinit var focusEngine: FocusLoopEngine
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        repository = UnloopRepository(this)
        silenceController = SilenceController(this, repository)
        focusEngine = FocusLoopEngine(this, repository, silenceController)
    }

    companion object {
        @Volatile
        lateinit var instance: UnloopApplication
            private set
    }
}
