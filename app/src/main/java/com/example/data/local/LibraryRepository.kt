package com.example.data.local

import kotlinx.coroutines.flow.Flow

class LibraryRepository(
    private val bookmarkDao: BookmarkDao,
    private val shortcutDao: ShortcutDao
) {
    val bookmarks: Flow<List<BookmarkEntity>> = bookmarkDao.getAllBookmarks()
    val shortcuts: Flow<List<ShortcutEntity>> = shortcutDao.getAllShortcuts()

    fun isBookmarked(url: String): Flow<Boolean> = bookmarkDao.isBookmarked(url)

    suspend fun toggleBookmark(title: String, url: String, currentlyBookmarked: Boolean) {
        if (currentlyBookmarked) {
            bookmarkDao.deleteBookmarkByUrl(url)
        } else {
            bookmarkDao.insertBookmark(
                BookmarkEntity(
                    title = title.ifBlank { url },
                    url = url,
                    isOnion = url.contains(".onion", ignoreCase = true)
                )
            )
        }
    }

    suspend fun addBookmark(title: String, url: String) {
        bookmarkDao.insertBookmark(
            BookmarkEntity(
                title = title.ifBlank { url },
                url = url,
                isOnion = url.contains(".onion", ignoreCase = true)
            )
        )
    }

    suspend fun deleteBookmark(id: Int) = bookmarkDao.deleteBookmarkById(id)

    suspend fun clearBookmarks() = bookmarkDao.deleteAllBookmarks()

    suspend fun addShortcut(title: String, url: String) {
        val cleanUrl = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
        val initials = title.trim()
            .split(" ")
            .filter { it.isNotEmpty() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "AT" }
        val palette = listOf(0xFF9B5DE5, 0xFF00BBF9, 0xFF00F5D4, 0xFFF15BB5, 0xFFFEE440, 0xFF34D399)
        val colorHex = palette[kotlin.math.abs(title.hashCode()) % palette.size]
        shortcutDao.insertShortcut(
            ShortcutEntity(
                title = title.trim(),
                url = cleanUrl,
                iconLabel = initials,
                accentColorHex = colorHex,
                sortOrder = 99
            )
        )
    }

    suspend fun updateShortcut(shortcut: ShortcutEntity) = shortcutDao.updateShortcut(shortcut)

    suspend fun deleteShortcut(id: Int) = shortcutDao.deleteShortcutById(id)
}
