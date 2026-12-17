package com.litemanga.reader

import android.app.Application
import androidx.room.Room
import com.litemanga.reader.database.AppDatabase
import com.litemanga.reader.library.LibraryRepository
import com.litemanga.reader.settings.SettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class App : Application() {
    val db by lazy { Room.databaseBuilder(this, AppDatabase::class.java, "manga.db").build() }
    val settings by lazy { SettingsStore(this) }
    val repo by lazy { LibraryRepository(this, db) }

    /** Outlives ViewModels; used to flush reading progress when the reader closes. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
}
