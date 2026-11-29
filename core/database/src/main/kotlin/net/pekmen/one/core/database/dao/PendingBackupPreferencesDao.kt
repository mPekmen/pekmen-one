package net.pekmen.one.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import net.pekmen.one.core.database.entity.PendingBackupPreferencesEntity

@Dao
interface PendingBackupPreferencesDao {
    @Upsert
    suspend fun save(pending: PendingBackupPreferencesEntity)

    @Query("SELECT * FROM pending_backup_preferences WHERE slot = 1")
    suspend fun get(): PendingBackupPreferencesEntity?

    @Query("DELETE FROM pending_backup_preferences WHERE slot = 1 AND restore_id = :restoreId")
    suspend fun clear(restoreId: String)
}
