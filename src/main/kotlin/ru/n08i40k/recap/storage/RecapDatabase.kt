package ru.n08i40k.recap.storage

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import org.telegram.messenger.ApplicationLoader

@Database(
    entities = [StoredMonth::class, StoredLogin::class],
    version = 3,
    exportSchema = false
)
abstract class RecapDatabase : RoomDatabase() {
    abstract fun storedMonthDao(): StoredMonthDao

    abstract fun storedLoginDao(): StoredLoginDao

    companion object {
        private const val NAME = "tg-recap"

        fun open(): RecapDatabase =
            Room.databaseBuilder(
                ApplicationLoader.applicationContext,
                RecapDatabase::class.java,
                NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}
