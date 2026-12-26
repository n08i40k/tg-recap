package ru.n08i40k.recap.storage

import androidx.room.ColumnInfo
import androidx.room.Entity
import ru.n08i40k.recap.core.history.Coverage

@Entity(
    tableName = "chat_month",
    primaryKeys = ["owner_user_id", "chat_id", "month", "time_zone", "is_mirrored"]
)
class StoredMonth(
    @ColumnInfo(name = "owner_user_id") val ownerUserId: Long,
    @ColumnInfo(name = "chat_id") val chatId: Long,
    @ColumnInfo(name = "month") val month: Int,
    @ColumnInfo(name = "time_zone") val timeZone: String,
    @ColumnInfo(name = "is_mirrored") val isMirrored: Boolean,
    @ColumnInfo(name = "algorithm_version") val algorithmVersion: Int,
    @ColumnInfo(name = "coverage") val coverage: Coverage,
    @ColumnInfo(name = "is_history_start") val isHistoryStart: Boolean,
    @ColumnInfo(name = "saved_at") val savedAt: Int,
    @ColumnInfo(name = "messages") val messages: Int,
    @ColumnInfo(name = "own_messages") val ownMessages: Int,
    @ColumnInfo(name = "payload", typeAffinity = ColumnInfo.BLOB) val payload: ByteArray,
)