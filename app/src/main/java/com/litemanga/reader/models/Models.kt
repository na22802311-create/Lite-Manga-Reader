package com.litemanga.reader.models

import androidx.annotation.StringRes
import androidx.compose.ui.graphics.Color
import com.litemanga.reader.R

enum class MangaFormat(val exts: Set<String>, val short: String) {
    ZIP(setOf("cbz", "zip"), "CBZ/ZIP"),
    RAR(setOf("cbr", "rar"), "CBR/RAR"),
    SEVEN_Z(setOf("cb7", "7z"), "CB7/7Z"),
    TAR(setOf("cbt", "tar"), "CBT"),
    PDF(setOf("pdf"), "PDF"),
    EPUB(setOf("epub"), "EPUB"),
    IMAGE(setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "avif"), "IMG"),
    FOLDER(emptySet(), "DIR");

    companion object {
        fun fromName(name: String): MangaFormat? {
            val ext = name.substringAfterLast('.', "").lowercase()
            return entries.firstOrNull { ext in it.exts }
        }

        fun isImage(name: String): Boolean {
            val base = name.substringAfterLast('/')
            return !name.contains("__MACOSX") && !base.startsWith(".") &&
                base.substringAfterLast('.', "").lowercase() in IMAGE.exts
        }
    }
}

enum class ThemeMode(@StringRes val label: Int) {
    SYSTEM(R.string.theme_system), DARK(R.string.theme_dark), LIGHT(R.string.theme_light)
}

enum class ReaderMode(@StringRes val label: Int) {
    SINGLE(R.string.mode_single), TWO_PAGE(R.string.mode_two), VERTICAL(R.string.mode_vertical),
    HORIZONTAL(R.string.mode_horizontal), WEBTOON(R.string.mode_webtoon)
}

enum class ReadingDirection(@StringRes val label: Int) {
    RTL(R.string.dir_rtl), LTR(R.string.dir_ltr)
}

enum class FitMode(@StringRes val label: Int) {
    SCREEN(R.string.fit_screen), WIDTH(R.string.fit_width)
}

enum class ReaderBg(@StringRes val label: Int, val color: Color, val content: Color) {
    BLACK(R.string.bg_black, Color.Black, Color.White),
    WHITE(R.string.bg_white, Color.White, Color.Black),
    GRAY(R.string.bg_gray, Color(0xFF3A3A3F), Color.White)
}

enum class OrientationPref(@StringRes val label: Int) {
    AUTO(R.string.orient_auto), PORTRAIT(R.string.orient_portrait), LANDSCAPE(R.string.orient_landscape)
}

enum class SortOrder(@StringRes val label: Int) {
    NAME(R.string.sort_name), NEWEST(R.string.sort_newest), LAST_READ(R.string.sort_last_read)
}
