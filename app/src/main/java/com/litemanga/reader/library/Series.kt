package com.litemanga.reader.library

import com.litemanga.reader.database.MangaEntity
import com.litemanga.reader.models.SortOrder
import com.litemanga.reader.utils.NaturalOrder

private val HASH_SUFFIX = Regex("_[0-9a-f]{6}$")

/** "Chapter 01_a3d984" -> "Chapter 01" (downloaders often append a hash to file names). */
fun cleanTitle(t: String): String = t.replace(HASH_SUFFIX, "")

/** Display name; chapters inside a folder are shown as "Series · Chapter". */
fun MangaEntity.label(showSeries: Boolean = true): String {
    val t = cleanTitle(title)
    return if (showSeries && folder.isNotBlank()) "$folder · $t" else t
}

fun MangaEntity.isFinished(): Boolean = pageCount > 0 && maxPage + 1 >= pageCount

fun chapterOrder(list: List<MangaEntity>): List<MangaEntity> =
    list.sortedWith { a, b -> NaturalOrder.compare(a.title, b.title) }

/** A folder holding several chapters = one series. */
class SeriesGroup(val name: String, chapters: List<MangaEntity>) {
    val chapters: List<MangaEntity> = chapterOrder(chapters)
    val cover: MangaEntity get() = chapters.firstOrNull { it.hasCover } ?: chapters.first()
    val finished: Int get() = chapters.count { it.isFinished() }
    val progress: Float get() = finished.toFloat() / chapters.size
}

sealed interface LibItem {
    val key: String

    class Single(val m: MangaEntity) : LibItem {
        override val key = "m${m.id}"
    }

    class Series(val g: SeriesGroup) : LibItem {
        override val key = "s${g.name}"
    }
}

/** Collapses folders with 2+ entries into series cards; everything else stays a single manga. */
fun buildItems(list: List<MangaEntity>, grouped: Boolean, sort: SortOrder): List<LibItem> {
    if (!grouped) return list.map { LibItem.Single(it) }
    val byFolder = list.filter { it.folder.isNotBlank() }.groupBy { it.folder }
    val seen = HashSet<String>()
    val items = ArrayList<LibItem>()
    for (m in list) {
        val chapters = byFolder[m.folder]
        if (chapters != null && chapters.size >= 2) {
            if (seen.add(m.folder)) items += LibItem.Series(SeriesGroup(m.folder, chapters))
        } else {
            items += LibItem.Single(m)
        }
    }
    fun name(i: LibItem) = when (i) { is LibItem.Single -> cleanTitle(i.m.title); is LibItem.Series -> i.g.name }
    fun added(i: LibItem) = when (i) { is LibItem.Single -> i.m.addedAt; is LibItem.Series -> i.g.chapters.maxOf { it.addedAt } }
    fun read(i: LibItem) = when (i) {
        is LibItem.Single -> i.m.lastReadAt ?: 0L
        is LibItem.Series -> i.g.chapters.maxOf { it.lastReadAt ?: 0L }
    }
    return when (sort) {
        SortOrder.NAME -> items.sortedWith { a, b -> NaturalOrder.compare(name(a), name(b)) }
        SortOrder.NEWEST -> items.sortedByDescending { added(it) }
        SortOrder.LAST_READ -> items.sortedByDescending { read(it) }
    }
}
