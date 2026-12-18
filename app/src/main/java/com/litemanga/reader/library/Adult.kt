package com.litemanga.reader.library

import com.litemanga.reader.database.MangaEntity
import java.net.URLDecoder

// shortcut: keyword match on names/paths only (no image or ComicInfo.xml analysis); extend the list when a title slips through.
private val ADULT = Regex(
    // Unambiguous words match anywhere: "NHentai", "Doujindesu", "Uncensored Manga".
    "(?i)hentai|doujin|uncensored|nsfw|porn|erotic|comicland" +
        // Short or ambiguous tokens need word boundaries ("Chapter 18", "xxxHOLiC" must not match).
        "|(?<![a-z0-9])(?:(?:18|19|21)\\+|r[-_ ]?18|xxx|smut|adults?[-_ ]only|dewasa)(?![a-z0-9])" +
        // Site names such as "Manhwa18.cc".
        "|(?:manhwa|manga|manhua|komik|webtoons?)[-_.]?18(?![0-9])",
)

fun looksAdult(vararg names: String): Boolean = names.any { ADULT.containsMatchIn(it) }

private fun decoded(uri: String) = runCatching { URLDecoder.decode(uri, "UTF-8") }.getOrDefault(uri)

/** True when the title, series folder or the full file path (which holds the source site folder) is marked 18+ / NSFW. */
fun MangaEntity.isAdult(): Boolean = looksAdult(title, folder, decoded(uri))
