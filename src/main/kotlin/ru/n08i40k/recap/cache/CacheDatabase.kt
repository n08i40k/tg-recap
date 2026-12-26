package ru.n08i40k.recap.cache

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.telegram.SQLite.SQLiteCursor
import org.telegram.SQLite.SQLiteDatabase
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.NotificationCenter
import org.telegram.messenger.NotificationCenter.NotificationCenterDelegate
import ru.n08i40k.recap.util.runOnMainThread

class CacheInvalidatedException : CancellationException("Client database was reset")

class CacheDatabase private constructor(
    private val accountId: Int
) {
    companion object {
        private val INVALIDATING_EVENTS = listOf(
            NotificationCenter.appDidLogout,
            NotificationCenter.didClearDatabase,
            NotificationCenter.onDatabaseReset
        )

        suspend fun <T> use(accountId: Int, block: suspend (CacheDatabase) -> T): T {
            val database = CacheDatabase(accountId)

            try {
                database.open()
                return block(database)
            } finally {
                database.close()
            }
        }
    }

    @Volatile
    private var isInvalidated = false

    private var connection: SQLiteDatabase? = null

    private val observer = NotificationCenterDelegate { _, _, _ -> isInvalidated = true }

    private fun open() {
        val storage = MessagesStorage.getInstance(accountId)

        if (storage.isDatabaseMigrationInProgress)
            throw CacheInvalidatedException()

        runOnMainThread {
            INVALIDATING_EVENTS.forEach {
                NotificationCenter.getInstance(accountId).addObserver(observer, it)
            }
        }

        val path = storage.databaseFiles
            .first { it.name == "cache4.db" }
            .path

        connection = SQLiteDatabase(path)
            .apply { executeFast("PRAGMA query_only = 1").stepThis().dispose() }
    }

    private fun close() {
        connection?.close()
        connection = null

        runOnMainThread {
            INVALIDATING_EVENTS.forEach {
                NotificationCenter.getInstance(accountId).removeObserver(observer, it)
            }
        }
    }

    suspend fun <T> query(
        sql: String,
        vararg args: Any,
        map: (SQLiteCursor) -> T
    ): List<T> {
        currentCoroutineContext().ensureActive()

        if (isInvalidated)
            throw CacheInvalidatedException()

        val cursor = connection!!.queryFinalized(sql, *args)

        try {
            return buildList {
                while (cursor.next())
                    add(map(cursor))
            }
        } finally {
            cursor.dispose()
        }
    }
}
