package pt.mcampilho.atestar.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface FuelDao {
    @Query("SELECT * FROM station")
    fun stations(): Flow<List<StationEntity>>

    @Query("SELECT * FROM price")
    fun prices(): Flow<List<PriceEntity>>

    @Query("DELETE FROM price")
    suspend fun clearPrices()

    @Query("DELETE FROM station")
    suspend fun clearStations()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertStations(items: List<StationEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPrices(items: List<PriceEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDetail(item: StationDetailEntity)

    @Query("SELECT * FROM station_detail WHERE stationId = :id")
    suspend fun detail(id: Int): StationDetailEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putMeta(item: MetaEntity)

    @Query("SELECT value FROM meta WHERE `key` = :key")
    suspend fun meta(key: String): String?

    /** Atomic swap: readers see either the old snapshot or the new one, never a mix. */
    @Transaction
    suspend fun replaceAll(stations: List<StationEntity>, prices: List<PriceEntity>, meta: List<MetaEntity>) {
        clearPrices()
        clearStations()
        insertStations(stations)
        insertPrices(prices)
        meta.forEach { putMeta(it) }
    }
}

@Database(entities = [StationEntity::class, PriceEntity::class, MetaEntity::class, StationDetailEntity::class], version = 2, exportSchema = false)
abstract class AtestarDatabase : RoomDatabase() {
    abstract fun fuelDao(): FuelDao

    companion object {
        /** The DB is only a cache of public data, so a schema change just rebuilds it. */
        fun create(context: Context): AtestarDatabase =
            Room.databaseBuilder(context.applicationContext, AtestarDatabase::class.java, "atestar.db")
                .fallbackToDestructiveMigration(true)
                .build()
    }
}

