package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Database(
    entities = [AccountEntity::class, InstanceEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun accountDao(): AccountDao
    abstract fun instanceDao(): InstanceDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kubelaunch_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

class LocalRepository(
    private val accountDao: AccountDao,
    private val instanceDao: InstanceDao
) {
    val accounts: Flow<List<AccountEntity>> = accountDao.observeAll()
    val instances: Flow<List<InstanceEntity>> = instanceDao.observeAll()

    suspend fun insertAccount(account: AccountEntity): Long = accountDao.insert(account)
    suspend fun updateAccount(account: AccountEntity) = accountDao.update(account)
    suspend fun deleteAccount(account: AccountEntity) = accountDao.delete(account)
    suspend fun accountCount(): Int = accountDao.count()

    suspend fun insertInstance(instance: InstanceEntity): Long = instanceDao.insert(instance)
    suspend fun updateInstance(instance: InstanceEntity) = instanceDao.update(instance)
    suspend fun deleteInstance(instance: InstanceEntity) = instanceDao.delete(instance)
    suspend fun markInstancePlayed(id: Long) = instanceDao.updateLastPlayed(id, System.currentTimeMillis())
    suspend fun instanceCount(): Int = instanceDao.count()
}
