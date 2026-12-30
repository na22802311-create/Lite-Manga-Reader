package com.litemanga.reader.models

import androidx.annotation.StringRes
import com.litemanga.reader.R

/** What a hardware key does while reading. Stored by [name]. */
enum class KeyAction(@StringRes val label: Int) {
    NEXT_PAGE(R.string.key_next_page),
    PREV_PAGE(R.string.key_prev_page),
    SCROLL_DOWN(R.string.key_scroll_down),
    SCROLL_UP(R.string.key_scroll_up),
    NEXT_CHAPTER(R.string.key_next_chapter),
    PREV_CHAPTER(R.string.key_prev_chapter),
    /** The key is left alone, so it keeps its normal job (the volume). */
    NONE(R.string.key_none),
}
