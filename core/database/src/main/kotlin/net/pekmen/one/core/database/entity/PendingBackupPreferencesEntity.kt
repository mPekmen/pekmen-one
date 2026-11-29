package net.pekmen.one.core.database.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_backup_preferences")
data class PendingBackupPreferencesEntity(
    @ColumnInfo(name = "restore_id") val restoreId: String,
    @ColumnInfo(name = "preferences_json") val preferencesJson: String,
    @PrimaryKey val slot: Int = 1
)
