package com.example.storage

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "game_profiles")
data class GameProfileEntity(
    @PrimaryKey val id: String,
    val name: String,
    val mcVersion: String,
    val loader: String,
    val javaVersion: Int,
    val gameDirName: String,
    val ramMb: Int,
    val rendererId: String,
    val jvmArgs: String,
    val lastPlayedMs: Long
)

@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val address: String,
    val port: Int,
    val lastLatencyMs: Int?,
    val lastOnline: Boolean?,
    val lastPlayersOnline: Int?,
    val lastPlayersMax: Int?,
    val lastMotd: String,
    val lastVersionName: String,
    val lastCheckedMs: Long
)

@Entity(tableName = "worlds")
data class WorldEntity(
    @PrimaryKey val id: String,
    val name: String,
    val folderName: String,
    val gameMode: String,
    val mcVersion: String,
    val sizeBytes: Long,
    val lastPlayedMs: Long,
    val backupCount: Int,
    val isImported: Boolean
)

@Entity(tableName = "downloads")
data class DownloadEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String, // full_version, mod, modpack, resourcepack, shader
    val url: String,
    val targetPath: String,
    val expectedSha1: String,
    val totalBytes: Long,
    val downloadedBytes: Long,
    val speedBytesPerSec: Long,
    val status: String, // queued, downloading, paused, completed, failed, cancelled
    val errorMessage: String?,
    val createdAtMs: Long,
    val totalFiles: Int = 1,
    val completedFiles: Int = 0,
    val etaSeconds: Long = -1L,
    val stage: String = "",
    val versionId: String = "",
    val loader: String = "VANILLA",
    val loaderVersion: String = ""
)

@Entity(tableName = "logs")
data class LauncherLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val timestampMs: Long,
    val level: String,
    val tag: String,
    val message: String
)

@Dao
interface LauncherDao {
    @Query("SELECT * FROM game_profiles ORDER BY lastPlayedMs DESC")
    fun observeProfiles(): Flow<List<GameProfileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: GameProfileEntity)

    @Query("DELETE FROM game_profiles WHERE id = :id")
    suspend fun deleteProfile(id: String)

    @Query("SELECT * FROM servers ORDER BY name ASC")
    fun observeServers(): Flow<List<ServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServer(server: ServerEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun deleteServer(id: String)

    @Query("SELECT * FROM worlds ORDER BY lastPlayedMs DESC")
    fun observeWorlds(): Flow<List<WorldEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWorld(world: WorldEntity)

    @Query("DELETE FROM worlds WHERE id = :id")
    suspend fun deleteWorld(id: String)

    @Query("SELECT * FROM downloads ORDER BY createdAtMs DESC")
    fun observeDownloads(): Flow<List<DownloadEntity>>

    @Query("SELECT * FROM downloads WHERE status IN ('downloading', 'queued')")
    suspend fun getActiveDownloadsSync(): List<DownloadEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDownload(download: DownloadEntity)

    @Query("DELETE FROM downloads WHERE status IN ('completed', 'failed', 'cancelled')")
    suspend fun clearFinishedDownloads()

    @Query("DELETE FROM downloads WHERE id = :id")
    suspend fun deleteDownload(id: String)

    @Query("SELECT * FROM logs ORDER BY timestampMs DESC LIMIT 200")
    fun observeLogs(): Flow<List<LauncherLogEntity>>

    @Insert
    suspend fun insertLog(log: LauncherLogEntity)

    @Query("DELETE FROM logs")
    suspend fun clearLogs()
}

@Database(
    entities = [
        GameProfileEntity::class,
        ServerEntity::class,
        WorldEntity::class,
        DownloadEntity::class,
        LauncherLogEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class LauncherDatabase : RoomDatabase() {
    abstract fun dao(): LauncherDao

    companion object {
        @Volatile
        private var INSTANCE: LauncherDatabase? = null

        fun getInstance(context: Context): LauncherDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    LauncherDatabase::class.java,
                    "gopal_launcher.db"
                ).fallbackToDestructiveMigration(true).build().also { INSTANCE = it }
            }
        }
    }
}
