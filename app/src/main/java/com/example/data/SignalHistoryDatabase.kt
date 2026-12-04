package com.example.data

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

@Entity(tableName = "signal_history")
data class SignalHistoryEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  val timestampMillis: Long,
  val pairSymbol: String,
  val modeTitle: String,
  val timeframeLabel: String,
  val directionLabel: String,
  val entryPriceFormatted: String,
  val stopLossFormatted: String,
  val takeProfitFormatted: String,
  val strengthPercent: Int,
  val reason: String,
  val sourceLabel: String,
)

@Dao
interface SignalHistoryDao {
  @Query("SELECT * FROM signal_history ORDER BY timestampMillis DESC LIMIT 200")
  fun observeHistory(): Flow<List<SignalHistoryEntity>>

  @Insert(onConflict = OnConflictStrategy.REPLACE)
  suspend fun insertSignal(entry: SignalHistoryEntity)

  @Query("DELETE FROM signal_history WHERE id = :id")
  suspend fun deleteById(id: Long)

  @Query("DELETE FROM signal_history")
  suspend fun clearAll()
}

@Database(entities = [SignalHistoryEntity::class], version = 1, exportSchema = false)
abstract class SignalHistoryDatabase : RoomDatabase() {
  abstract fun signalHistoryDao(): SignalHistoryDao

  companion object {
    @Volatile private var INSTANCE: SignalHistoryDatabase? = null

    fun getInstance(context: Context): SignalHistoryDatabase {
      return INSTANCE
        ?: synchronized(this) {
          Room.databaseBuilder(
              context.applicationContext,
              SignalHistoryDatabase::class.java,
              "signalfx_history.db",
            )
            .build()
            .also { INSTANCE = it }
        }
    }
  }
}

class SignalHistoryRepository(private val dao: SignalHistoryDao) {
  val history: Flow<List<SignalHistoryEntity>> = dao.observeHistory()

  suspend fun recordSignal(entry: SignalHistoryEntity) {
    dao.insertSignal(entry)
  }

  suspend fun deleteById(id: Long) {
    dao.deleteById(id)
  }

  suspend fun clearAll() {
    dao.clearAll()
  }
}
