package dev.redfox.thunder.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

enum class SessionKind { Charge, Discharge }

/** One stretch between plugging in and unplugging (or the reverse). */
@Entity(tableName = "sessions")
data class SessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: SessionKind,
    val startMs: Long,
    val endMs: Long,
    val startLevel: Int,
    val endLevel: Int,
    /** Gained while charging, used while discharging. Always positive. */
    val mah: Float,
    val avgMa: Int,
    val peakMa: Int,
    val maxTempC: Float,
    val screenOnMs: Long = 0,
    val screenOffMs: Long = 0,
    val deepSleepMs: Long = 0,
    val screenOnMah: Float = 0f,
    val screenOffMah: Float = 0f,
    /** For charges that added over 60%: what a full battery would hold, judged from this one. */
    val capacityMah: Int? = null,
    val plug: String = "",
) {
    val durationMs: Long get() = endMs - startMs
    val levelChange: Int get() = endLevel - startLevel
}

/** A reading kept for graphs, about one every 30 seconds while the screen is on, fewer while it's off. */
@Entity(tableName = "samples")
data class SampleEntity(
    @PrimaryKey val timeMs: Long,
    val level: Int,
    val currentMa: Int,
    val voltageMv: Int,
    val tempC: Float,
    val screenOn: Boolean,
)

/** What an app cost on one day: time in front and the battery drawn meanwhile. */
@Entity(tableName = "app_usage", primaryKeys = ["day", "pkg"])
data class AppUsageEntity(
    val day: String,
    val pkg: String,
    val foregroundMs: Long,
    val mah: Float,
)

@Dao
interface SessionDao {
    @Insert suspend fun insert(session: SessionEntity): Long
    @Query("SELECT * FROM sessions ORDER BY startMs DESC") fun all(): Flow<List<SessionEntity>>
    @Query("SELECT * FROM sessions WHERE capacityMah IS NOT NULL ORDER BY startMs DESC")
    fun measured(): Flow<List<SessionEntity>>
    @Query("DELETE FROM sessions") suspend fun clear()
}

@Dao
interface SampleDao {
    @Insert(onConflict = androidx.room.OnConflictStrategy.REPLACE) suspend fun insert(sample: SampleEntity)
    @Query("SELECT * FROM samples WHERE timeMs >= :from ORDER BY timeMs") fun since(from: Long): Flow<List<SampleEntity>>
    @Query("SELECT * FROM samples WHERE timeMs BETWEEN :from AND :to ORDER BY timeMs")
    suspend fun between(from: Long, to: Long): List<SampleEntity>
    @Query("DELETE FROM samples WHERE timeMs < :before") suspend fun prune(before: Long)
}

@Dao
interface AppUsageDao {
    @Upsert suspend fun upsert(rows: List<AppUsageEntity>)
    @Query("SELECT * FROM app_usage WHERE day = :day ORDER BY mah DESC, foregroundMs DESC")
    fun day(day: String): Flow<List<AppUsageEntity>>
    @Query("SELECT * FROM app_usage WHERE day = :day") suspend fun dayOnce(day: String): List<AppUsageEntity>
    @Query("DELETE FROM app_usage WHERE day < :before") suspend fun prune(before: String)
}

@Database(entities = [SessionEntity::class, SampleEntity::class, AppUsageEntity::class], version = 1)
abstract class ThunderDb : RoomDatabase() {
    abstract fun sessions(): SessionDao
    abstract fun samples(): SampleDao
    abstract fun usage(): AppUsageDao

    companion object {
        fun open(context: Context): ThunderDb =
            Room.databaseBuilder(context, ThunderDb::class.java, "thunder.db").build()
    }
}
