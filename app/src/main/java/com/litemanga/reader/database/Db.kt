package com.litemanga.reader.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "manga", indices = [Index(value = ["uri"], unique = true)])
data class MangaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val uri: String,
    val title: String,
    val format: String,
    val folder: String = "",
    val sizeBytes: Long = 0,
    val pageCount: Int = 0,
    val addedAt: Long,
    val lastReadAt: Long? = null,
    val lastPage: Int = 0,
    /** Highest page index reached; -1 = never opened. */
    val maxPage: Int = -1,
    val favorite: Boolean = false,
    val hasCover: Boolean = false,
)

@Entity(
    tableName = "bookmark",
    foreignKeys = [ForeignKey(MangaEntity::class, ["id"], ["mangaId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["mangaId", "page"], unique = true)],
)
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mangaId: Long,
    val page: Int,
    val createdAt: Long,
)

data class BookmarkWithTitle(val id: Long, val mangaId: Long, val page: Int, val createdAt: Long, val title: String)

@Dao
interface MangaDao {
    @Query("SELECT * FROM manga") fun all(): Flow<List<MangaEntity>>
    @Query("SELECT * FROM manga") suspend fun snapshot(): List<MangaEntity>
    @Query("SELECT * FROM manga WHERE id = :id") suspend fun get(id: Long): MangaEntity?
    @Query("SELECT * FROM manga WHERE uri = :uri") suspend fun byUri(uri: String): MangaEntity?
    @Query("SELECT * FROM manga WHERE folder = :folder") suspend fun byFolder(folder: String): List<MangaEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(m: MangaEntity): Long
    @Query("UPDATE manga SET favorite = :fav WHERE id = :id") suspend fun setFavorite(id: Long, fav: Boolean)
    @Query("UPDATE manga SET lastPage = :page, maxPage = MAX(maxPage, :page), lastReadAt = :time WHERE id = :id")
    suspend fun saveProgress(id: Long, page: Int, time: Long)
    @Query("UPDATE manga SET pageCount = :pages, hasCover = :cover WHERE id = :id")
    suspend fun setMeta(id: Long, pages: Int, cover: Boolean)
    @Query("UPDATE manga SET lastPage = :last, maxPage = :max, lastReadAt = :time, favorite = :fav WHERE id = :id")
    suspend fun restore(id: Long, last: Int, max: Int, time: Long?, fav: Boolean)
    @Query("DELETE FROM manga WHERE id = :id") suspend fun delete(id: Long)
    @Query("DELETE FROM manga WHERE id IN (:ids)") suspend fun deleteAll(ids: List<Long>)
    @Query("UPDATE manga SET folder = :folder WHERE id = :id") suspend fun setFolder(id: Long, folder: String)
    @Query("UPDATE manga SET lastReadAt = NULL") suspend fun clearHistory()
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmark WHERE mangaId = :id ORDER BY page") fun forManga(id: Long): Flow<List<BookmarkEntity>>
    @Query("SELECT b.id AS id, b.mangaId AS mangaId, b.page AS page, b.createdAt AS createdAt, m.title AS title FROM bookmark b JOIN manga m ON m.id = b.mangaId ORDER BY b.createdAt DESC")
    fun allWithTitle(): Flow<List<BookmarkWithTitle>>
    @Query("SELECT * FROM bookmark") suspend fun snapshot(): List<BookmarkEntity>
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(b: BookmarkEntity)
    @Query("DELETE FROM bookmark WHERE mangaId = :id AND page = :page") suspend fun delete(id: Long, page: Int)
}

@Database(entities = [MangaEntity::class, BookmarkEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun manga(): MangaDao
    abstract fun bookmarks(): BookmarkDao
}
