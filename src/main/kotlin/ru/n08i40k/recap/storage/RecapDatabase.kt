package ru.n08i40k.recap.storage

import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.telegram.messenger.ApplicationLoader

@Database(
    entities = [StoredMonth::class, StoredLogin::class, StoredChannelSnapshot::class],
    version = 5,
    exportSchema = false
)
abstract class RecapDatabase : RoomDatabase() {
    abstract fun storedMonthDao(): StoredMonthDao

    abstract fun storedLoginDao(): StoredLoginDao

    abstract fun channelSnapshotDao(): ChannelSnapshotDao

    companion object {
        private const val NAME = "recap"

        fun open(): RecapDatabase =
            Room.databaseBuilder(
                ApplicationLoader.applicationContext,
                RecapDatabase::class.java,
                NAME
            )
                .setJournalMode(JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(AddMirroredMonths, AddChannelSnapshots)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}

// история, загруженная с сервера, должна пережить обновление
private object AddMirroredMonths : Migration(3, 4) {
    private const val COLUMNS =
        "owner_user_id, chat_id, month, time_zone, algorithm_version, coverage, " +
                "is_history_start, saved_at, messages, own_messages, payload"

    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE chat_month RENAME TO chat_month_old")

        db.execSQL(
            """
            CREATE TABLE chat_month (
                owner_user_id INTEGER NOT NULL,
                chat_id INTEGER NOT NULL,
                month INTEGER NOT NULL,
                time_zone TEXT NOT NULL,
                is_mirrored INTEGER NOT NULL,
                algorithm_version INTEGER NOT NULL,
                coverage TEXT NOT NULL,
                is_history_start INTEGER NOT NULL,
                saved_at INTEGER NOT NULL,
                messages INTEGER NOT NULL,
                own_messages INTEGER NOT NULL,
                payload BLOB NOT NULL,
                PRIMARY KEY(owner_user_id, chat_id, month, time_zone, is_mirrored)
            )
            """
        )

        db.execSQL(
            "INSERT INTO chat_month ($COLUMNS, is_mirrored) SELECT $COLUMNS, 0 FROM chat_month_old"
        )
        db.execSQL("DROP TABLE chat_month_old")
    }
}

private object AddChannelSnapshots : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) =
        db.execSQL(
            """
            CREATE TABLE channel_snapshot (
                owner_user_id INTEGER NOT NULL,
                channel_id INTEGER NOT NULL,
                period_start INTEGER NOT NULL,
                period_end INTEGER NOT NULL,
                time_zone TEXT NOT NULL,
                version INTEGER NOT NULL,
                saved_at INTEGER NOT NULL,
                payload BLOB NOT NULL,
                PRIMARY KEY(owner_user_id, channel_id, period_start, period_end, time_zone)
            )
            """
        )
}
