package app.vii.player.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ProfileEntity::class,
        WatchProgressEntity::class,
        MyListEntity::class,
        AddonEntity::class,
        ProviderHealthEntity::class,
        DownloadRecordEntity::class,
        SearchHistoryEntity::class,
        CrossIdEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class ViiDatabase : RoomDatabase() {
    abstract fun profileDao(): ProfileDao
    abstract fun watchProgressDao(): WatchProgressDao
    abstract fun myListDao(): MyListDao
    abstract fun addonDao(): AddonDao
    abstract fun providerHealthDao(): ProviderHealthDao
    abstract fun downloadRecordDao(): DownloadRecordDao
    abstract fun searchHistoryDao(): SearchHistoryDao
    abstract fun crossIdDao(): CrossIdDao

    companion object {
        fun build(context: Context): ViiDatabase =
            Room.databaseBuilder(
                context.applicationContext,
                ViiDatabase::class.java,
                "vii.db",
            )
                .fallbackToDestructiveMigration()
                .build()
    }
}
