package ru.n08i40k.recap.storage

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Entity(
    tableName = "channel_snapshot",
    primaryKeys = ["owner_user_id", "channel_id", "period_start", "period_end", "time_zone"]
)
class StoredChannelSnapshot(
    @ColumnInfo(name = "owner_user_id") val ownerUserId: Long,
    @ColumnInfo(name = "channel_id") val channelId: Long,
    @ColumnInfo(name = "period_start") val periodStart: Long,
    @ColumnInfo(name = "period_end") val periodEnd: Long,
    @ColumnInfo(name = "time_zone") val timeZone: String,
    @ColumnInfo(name = "version") val version: Int,
    @ColumnInfo(name = "saved_at") val savedAt: Int,
    @ColumnInfo(name = "payload", typeAffinity = ColumnInfo.BLOB) val payload: ByteArray,
)

@Dao
interface ChannelSnapshotDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(snapshot: StoredChannelSnapshot)

    @Query(
        """
        SELECT * FROM channel_snapshot
        WHERE owner_user_id = :ownerUserId AND channel_id = :channelId AND time_zone = :timeZone
            AND period_start = :periodStart AND period_end = :periodEnd AND version = :version
        """
    )
    suspend fun find(
        ownerUserId: Long,
        channelId: Long,
        periodStart: Long,
        periodEnd: Long,
        timeZone: String,
        version: Int
    ): StoredChannelSnapshot?

    @Query("DELETE FROM channel_snapshot WHERE version != :version")
    suspend fun deleteOutdated(version: Int)

    @Query("DELETE FROM channel_snapshot WHERE owner_user_id NOT IN (:ownerUserIds)")
    suspend fun deleteAllExcept(ownerUserIds: List<Long>)

    @Query("DELETE FROM channel_snapshot")
    suspend fun deleteAll()
}
