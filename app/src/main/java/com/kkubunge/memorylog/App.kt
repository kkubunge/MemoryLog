package com.kkubunge.memorylog

import android.app.Application
import com.kkubunge.memorylog.data.MemoryLogRepository
import com.kkubunge.memorylog.update.AppUpdater

class App : Application() {
    lateinit var repository: MemoryLogRepository
        private set

    lateinit var updater: AppUpdater
        private set

    override fun onCreate() {
        super.onCreate()
        repository = MemoryLogRepository(applicationContext)
        updater = AppUpdater(applicationContext)
    }
}
