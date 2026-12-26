package ru.n08i40k.recap.storage

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ru.n08i40k.recap.core.history.Coverage

class StoredMonthSummary(
    @ColumnInfo(name = "month") val month: Int,
    @ColumnInfo(name = "coverage") val coverage: Coverage,
    @ColumnInfo(name = "is_history_start") val isHistoryStart: Boolean,
    @ColumnInfo(name = "saved_at") val savedAt: Int,
    @ColumnInfo(name = "messages") val messages: Int,
    @ColumnInfo(name = "own_messages") val ownMessages: Int,
)

@Dao
interface StoredMonthDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(months: List<StoredMonth>)

    @Query(
        """
        SELECT month, coverage, is_history_start, saved_at, messages, own_messages FROM chat_month
        WHERE owner_user_id = :ownerUserId AND chat_id = :chatId AND time_zone = :timeZone
            AND is_mirrored = :isMirrored
        """
    )
    suspend fun findSummaries(
        ownerUserId: Long,
        chatId: Long,
        timeZone: String,
        isMirrored: Boolean
    ): List<StoredMonthSummary>

    @Query(
        """
        SELECT payload FROM chat_month
        WHERE owner_user_id = :ownerUserId AND chat_id = :chatId AND time_zone = :timeZone
            AND is_mirrored = :isMirrored
        ORDER BY month
        """
    )
    suspend fun findPayloads(
        ownerUserId: Long,
        chatId: Long,
        timeZone: String,
        isMirrored: Boolean
    ): List<ByteArray>

    @Query(
        """
        SELECT DISTINCT month FROM chat_month
        WHERE owner_user_id = :ownerUserId AND time_zone = :timeZone AND messages > 0
        ORDER BY month
        """
    )
    suspend fun findMonths(ownerUserId: Long, timeZone: String): List<Int>

    @Query("DELETE FROM chat_month WHERE algorithm_version != :algorithmVersion")
    suspend fun deleteOutdated(algorithmVersion: Int)

    @Query("DELETE FROM chat_month WHERE owner_user_id NOT IN (:ownerUserIds)")
    suspend fun deleteAllExcept(ownerUserIds: List<Long>)

    @Query("DELETE FROM chat_month")
    suspend fun deleteAll()
}