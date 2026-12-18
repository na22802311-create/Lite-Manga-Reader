package com.litemanga.reader.library

import com.litemanga.reader.database.MangaEntity

// shortcut: keyword match on file/folder names only (no image or ComicInfo.xml analysis); extend the list when a title slips through.
private val ADULT = Regex(
    "(?i)(?<![a-z0-9])((?:18|19|21)\\+|r[-_ ]?18|nsfw|hentai|adults?[-_ ]only|smut|erotica?|uncensored|porn|xxx|dewasa)(?![a-z0-9])",
)

fun looksAdult(vararg names: String): Boolean = names.any { ADULT.containsMatchIn(it) }

/** True when the title or its folder (series) is marked 18+ / NSFW. */
fun MangaEntity.isAdult(): Boolean = looksAdult(title, folder)
