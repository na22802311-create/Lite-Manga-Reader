package com.litemanga.reader.reader

import android.view.KeyEvent

/**
 * Routes the hardware volume keys to the reader. The reader sets [handler] only while Keybind is ON and it is on
 * screen (and clears it on leaving), so the keys behave normally in every other situation.
 */
object KeyRouter {
    /** Gets the key code; returns true when it used the key, false to let the system handle it (volume). */
    @Volatile var handler: ((Int) -> Boolean)? = null

    private var swallowing = false // main thread only: the press in progress was ours

    fun dispatch(e: KeyEvent): Boolean {
        if (e.keyCode != KeyEvent.KEYCODE_VOLUME_UP && e.keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) return false
        return when {
            e.action == KeyEvent.ACTION_DOWN && e.repeatCount == 0 -> {
                swallowing = handler?.invoke(e.keyCode) == true
                swallowing
            }
            e.action == KeyEvent.ACTION_DOWN -> swallowing // key held: no repeated action, and no volume change either
            else -> swallowing.also { swallowing = false } // ACTION_UP
        }
    }
}
