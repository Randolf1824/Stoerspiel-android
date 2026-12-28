// SPDX-License-Identifier: GPL-3.0-or-later
package de.rholab.stoerspiel.data.db

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

private const val NOT_INSERTED = -1L

/**
 * One training (SPEC 5.3).
 *
 * @property startedAt as in the files, so that local time and offset are both kept
 * @property totalDuration in seconds
 */
@Entity(tableName = "training_log")
data class TrainingLog(
    @PrimaryKey val uuid: String,
    @ColumnInfo("started_at") val startedAt: String,
    @ColumnInfo("plan_id") val planId: String,
    @ColumnInfo("plan_name") val planName: String,
    @ColumnInfo("total_duration") val totalDuration: Int,
    val aborted: Boolean,
    val partner: String?,
    val note: String?,
)

/**
 * One exercise of a training.
 *
 * @property position from 0, in the order of the plan; the same exercise may come more than once
 * @property active in seconds
 */
@Entity(
    tableName = "logged_exercise",
    primaryKeys = ["uuid", "position"],
    foreignKeys = [
        ForeignKey(
            entity = TrainingLog::class,
            parentColumns = ["uuid"],
            childColumns = ["uuid"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class LoggedExercise(
    val uuid: String,
    val position: Int,
    @ColumnInfo("exercise_id") val exerciseId: String,
    val name: String,
    val active: Int,
    val skipped: Boolean,
)

/** @property exercises in no particular order */
data class LoggedTraining(
    @Embedded val log: TrainingLog,
    @Relation(parentColumn = "uuid", entityColumn = "uuid") val exercises: List<LoggedExercise>,
)

@Dao
interface HistoryDao {
    // In a transaction, because a long result is read in several windows. Room asks for the exercises in portions,
    // so that a statement never has more variables than SQLite allows (999 before Android 11).
    @Transaction
    @Query("SELECT * FROM training_log")
    fun trainings(): Flow<List<LoggedTraining>>

    // In a transaction for the same reason.
    @Transaction
    @Query("SELECT uuid FROM training_log")
    fun uuids(): Flow<List<String>>

    @Query("SELECT EXISTS(SELECT 1 FROM training_log WHERE uuid = :uuid)")
    suspend fun exists(uuid: String): Boolean

    /**
     * Adds those trainings whose `uuid` is not there yet, all of them or none. The others are left as they are,
     * with their exercises.
     *
     * @return the number of trainings added
     */
    @Transaction
    suspend fun add(trainings: List<LoggedTraining>): Int {
        val rows = insertLogs(trainings.map { it.log })
        val added = trainings.filterIndexed { index, _ -> rows[index] != NOT_INSERTED }
        insertExercises(added.flatMap { it.exercises })
        return added.size
    }

    // Never REPLACE: it would delete the training there is, and its exercises with it.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertLogs(logs: List<TrainingLog>): List<Long>

    @Insert
    suspend fun insertExercises(exercises: List<LoggedExercise>)

    /** @return the number of trainings changed: 1, or 0 if there is none with this `uuid` */
    @Query("UPDATE training_log SET partner = :partner, note = :note WHERE uuid = :uuid")
    suspend fun edit(uuid: String, partner: String?, note: String?): Int

    @Query("DELETE FROM training_log WHERE uuid = :uuid")
    suspend fun delete(uuid: String)
}

/**
 * The training log (SPEC 5.2). It exists nowhere else, so a new version needs a migration, never a destructive one;
 * the schema of each version is kept in `app/schemas`.
 */
@Database(entities = [TrainingLog::class, LoggedExercise::class], version = 1)
abstract class HistoryDatabase : RoomDatabase() {
    abstract fun history(): HistoryDao

    companion object {
        /** There must be only one open instance in the process. */
        fun open(context: Context): HistoryDatabase =
            Room.databaseBuilder(context.applicationContext, HistoryDatabase::class.java, "history.db").build()
    }
}
