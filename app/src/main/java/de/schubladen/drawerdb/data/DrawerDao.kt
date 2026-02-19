package de.schubladen.drawerdb.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DrawerDao {

    @Query("SELECT * FROM drawers WHERE cabinet = :cabinet ORDER BY row ASC, col ASC")
    fun observeCabinet(cabinet: String): Flow<List<DrawerEntity>>

    @Query("SELECT * FROM drawers ORDER BY cabinet ASC, row ASC, col ASC")
    fun observeAll(): Flow<List<DrawerEntity>>

    @Query("SELECT COUNT(*) FROM drawers")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(items: List<DrawerEntity>)

    @Update
    suspend fun update(item: DrawerEntity)
}
