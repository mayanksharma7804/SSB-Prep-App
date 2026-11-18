package com.ssbprep.core.data.db

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * One practice attempt (a single test, or one part of a full dossier — linked by [dossierRunId]).
 * Stored only on the device.
 */
@Entity(tableName = "attempts")
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val test: String,            // TAT / WAT / SRT / SDT
    val setNumber: Int,
    val mode: String,            // Timed / Normal
    val startedAt: Long,
    val finishedAt: Long? = null,
    val responsesJson: String = "[]",
    /** What was shown, in order: WAT words / SRT situations / SDT headings / TAT picture ids. */
    val promptsJson: String = "[]",
    val itemCount: Int,
    val answeredCount: Int = 0,
    val reachedIndex: Int = 0,
    val dossierRunId: Long? = null,
)

@Entity(tableName = "sdt_draft")
data class SdtDraftEntity(
    @PrimaryKey val id: Int = 0,
    val answersJson: String,
    val updatedAt: Long,
)

@Dao
interface AttemptDao {
    @Insert suspend fun insert(a: AttemptEntity): Long
    @Update suspend fun update(a: AttemptEntity)
    @Query("SELECT * FROM attempts WHERE id = :id") suspend fun get(id: Long): AttemptEntity?
    @Query("SELECT * FROM attempts ORDER BY startedAt DESC") fun observeAll(): Flow<List<AttemptEntity>>
    @Query("SELECT * FROM attempts WHERE dossierRunId = :runId ORDER BY startedAt") suspend fun forDossierRun(runId: Long): List<AttemptEntity>
    @Query("DELETE FROM attempts") suspend fun clear()

    @Query("SELECT * FROM sdt_draft WHERE id = 0") suspend fun sdtDraft(): SdtDraftEntity?
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE) suspend fun saveSdtDraft(d: SdtDraftEntity)
}

@Database(entities = [AttemptEntity::class, SdtDraftEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun attempts(): AttemptDao
}
