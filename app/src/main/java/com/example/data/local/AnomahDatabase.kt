package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@Database(
    entities = [BookmarkEntity::class, ShortcutEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AnomahDatabase : RoomDatabase() {
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun shortcutDao(): ShortcutDao

    companion object {
        @Volatile
        private var INSTANCE: AnomahDatabase? = null

        fun getInstance(context: Context): AnomahDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(appContext: Context): AnomahDatabase {
            return Room.databaseBuilder(
                appContext,
                AnomahDatabase::class.java,
                "anomah_tor.db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                            val dao = getInstance(appContext).shortcutDao()
                            if (dao.countShortcuts() == 0) {
                                dao.insertShortcuts(defaultShortcuts())
                            }
                        }
                    }
                })
                .build()
        }

        private fun defaultShortcuts(): List<ShortcutEntity> = listOf(
            ShortcutEntity(
                title = "Tor Check",
                url = "https://check.torproject.org/",
                iconLabel = "TC",
                accentColorHex = 0xFF9B5DE5,
                sortOrder = 0
            ),
            ShortcutEntity(
                title = "DuckDuckGo .onion",
                url = "https://duckduckgogg42xjoc72x3sjasowoarfbgcmvfimaftt6twagswzczad.onion/",
                iconLabel = "DD",
                accentColorHex = 0xFFDE5833,
                sortOrder = 1
            ),
            ShortcutEntity(
                title = "ProPublica .onion",
                url = "https://p53lf57qovyuvwsc6xnrppyply3vtqm7l6pcobkmyqsiofyeznfu5uqd.onion/",
                iconLabel = "PP",
                accentColorHex = 0xFF3A86FF,
                sortOrder = 2
            ),
            ShortcutEntity(
                title = "Startpage",
                url = "https://www.startpage.com/",
                iconLabel = "SP",
                accentColorHex = 0xFF6573FF,
                sortOrder = 3
            ),
            ShortcutEntity(
                title = "Wikipedia",
                url = "https://www.wikipedia.org/",
                iconLabel = "WK",
                accentColorHex = 0xFF64748B,
                sortOrder = 4
            ),
            ShortcutEntity(
                title = "Brave Search",
                url = "https://search.brave.com/",
                iconLabel = "BR",
                accentColorHex = 0xFFFB542B,
                sortOrder = 5
            )
        )
    }
}
