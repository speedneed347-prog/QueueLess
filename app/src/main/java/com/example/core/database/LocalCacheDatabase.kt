package com.example.core.database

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

@Entity(tableName = "cached_businesses")
data class CachedBusinessEntity(
    @PrimaryKey val id: String,
    val ownerId: String,
    val name: String,
    val category: String,
    val description: String?,
    val address: String,
    val city: String,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val googleMapsUrl: String? = null,
    val openingHoursSummary: String,
    val schedulingPolicy: String,
    val verificationStatus: String,
    val acceptingTokens: Boolean,
    val temporarilyClosed: Boolean = false,
    val enabledFeaturesCsv: String? = null,
    val cachedAtMillis: Long
)

@Entity(tableName = "cached_bookings")
data class CachedBookingEntity(
    @PrimaryKey val id: String,
    val customerId: String,
    val businessId: String,
    val businessName: String,
    val serviceName: String,
    val displayToken: String,
    val sequenceNumber: Long,
    val status: String,
    val qrTokenReference: String,
    val dateKey: String,
    val cachedAtMillis: Long
)

@Dao
interface CachedBusinessDao {
    @Query("SELECT * FROM cached_businesses ORDER BY name ASC")
    fun observeBusinesses(): Flow<List<CachedBusinessEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedBusinessEntity>)

    @Query("DELETE FROM cached_businesses")
    suspend fun clearAll()
}

@Dao
interface CachedBookingDao {
    @Query("SELECT * FROM cached_bookings WHERE customerId = :userId ORDER BY cachedAtMillis DESC")
    fun observeBookingsForUser(userId: String): Flow<List<CachedBookingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<CachedBookingEntity>)

    @Query("DELETE FROM cached_bookings WHERE customerId = :userId")
    suspend fun clearForUser(userId: String)
}

@Database(
    entities = [CachedBusinessEntity::class, CachedBookingEntity::class],
    version = 3,
    exportSchema = false
)
abstract class QueueLessDatabase : RoomDatabase() {
    abstract fun cachedBusinessDao(): CachedBusinessDao
    abstract fun cachedBookingDao(): CachedBookingDao

    companion object {
        @Volatile
        private var INSTANCE: QueueLessDatabase? = null

        fun getInstance(context: Context): QueueLessDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    QueueLessDatabase::class.java,
                    "queueless_local_cache.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
