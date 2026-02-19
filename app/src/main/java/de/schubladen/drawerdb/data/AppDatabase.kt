package de.schubladen.drawerdb.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.RoomDatabase.Callback
import de.schubladen.drawerdb.model.CabinetSpec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [DrawerEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun drawerDao(): DrawerDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val db = Room.databaseBuilder(context, AppDatabase::class.java, "drawerdb.db")
                    .addCallback(object : Callback() {
                        override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch { seedIfEmpty(context) }
                        }
                    })
                    .build()
                INSTANCE = db
                db
            }
        }

        private suspend fun seedIfEmpty(context: Context) {
            val db = get(context)
            val dao = db.drawerDao()
            if (dao.countAll() > 0) return

            val seed = buildList {
                CabinetSpec.entries.forEach { cab ->
                    for (r in 1..cab.rows) {
                        for (c in 1..cab.cols) {
                            add(DrawerEntity(cabinet = cab.id, row = r, col = c))
                        }
                    }
                }
            }
            dao.insertAll(seed)
        }
    }
}
