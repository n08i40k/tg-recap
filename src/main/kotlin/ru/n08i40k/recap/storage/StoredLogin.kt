package ru.n08i40k.recap.storage

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import ru.n08i40k.recap.core.account.LoginKind

@Entity(
    tableName = "login",
    primaryKeys = ["owner_user_id", "date", "kind"]
)
class StoredLogin(
    @ColumnInfo(name = "owner_user_id") val ownerUserId: Long,
    @ColumnInfo(name = "date") val date: Int,
    @ColumnInfo(name = "kind") val kind: LoginKind,
    @ColumnInfo(name = "device") val device: String?,
    @ColumnInfo(name = "place") val place: String?,
)

@Dao
interface StoredLoginDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(logins: List<StoredLogin>)

    @Query("SELECT * FROM login WHERE owner_user_id = :ownerUserId ORDER BY date")
    suspend fun find(ownerUserId: Long): List<StoredLogin>

    @Query("DELETE FROM login WHERE owner_user_id NOT IN (:ownerUserIds)")
    suspend fun deleteAllExcept(ownerUserIds: List<Long>)

    @Query("DELETE FROM login")
    suspend fun deleteAll()
}
