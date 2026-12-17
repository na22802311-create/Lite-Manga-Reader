package com.litemanga.reader.settings

import android.app.Application
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.litemanga.reader.App
import kotlinx.coroutines.launch

interface PrefSetter {
    fun setEnum(key: Preferences.Key<String>, value: Enum<*>)
    fun <T> set(key: Preferences.Key<T>, value: T)
}

abstract class PrefsViewModel(app: Application) : AndroidViewModel(app), PrefSetter {
    protected val settings: SettingsStore = (app as App).settings

    override fun setEnum(key: Preferences.Key<String>, value: Enum<*>) {
        viewModelScope.launch { settings.set(key, value.name) }
    }

    override fun <T> set(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch { settings.set(key, value) }
    }
}
