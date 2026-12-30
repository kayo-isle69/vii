package app.vii.player.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    @Query("SELECT * FROM profiles ORDER BY createdAtEpochMs ASC")
    fun observeAll(): Flow<List<ProfileEntity>>

    @Query("SELECT * FROM profiles ORDER BY createdAtEpochMs ASC")
    suspend fun getAll(): List<ProfileEntity>

    @Query("SELECT * FROM profiles WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): ProfileEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(profile: ProfileEntity)

    @Query("DELETE FROM profiles WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface WatchProgressDao {
    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId ORDER BY updatedAtEpochMs DESC LIMIT 20")
    fun observeContinueWatching(profileId: String): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId")
    suspend fun getAllForProfile(profileId: String): List<WatchProgressEntity>

    @Query("SELECT * FROM watch_progress WHERE profileId = :profileId AND mediaId = :mediaId LIMIT 1")
    suspend fun get(profileId: String, mediaId: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(progress: WatchProgressEntity)

    @Query("DELETE FROM watch_progress WHERE profileId = :profileId AND mediaId = :mediaId")
    suspend fun delete(profileId: String, mediaId: String)
}

@Dao
interface MyListDao {
    @Query("SELECT * FROM my_list WHERE profileId = :profileId ORDER BY addedAtEpochMs DESC")
    fun observeForProfile(profileId: String): Flow<List<MyListEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM my_list WHERE profileId = :profileId AND mediaId = :mediaId)")
    fun observeInList(profileId: String, mediaId: String): Flow<Boolean>

    @Query("SELECT * FROM my_list WHERE profileId = :profileId")
    suspend fun getAllForProfile(profileId: String): List<MyListEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: MyListEntity)

    @Query("DELETE FROM my_list WHERE profileId = :profileId AND mediaId = :mediaId")
    suspend fun delete(profileId: String, mediaId: String)
}

@Dao
interface AddonDao {
    @Query("SELECT * FROM addons ORDER BY priority ASC, addedAtEpochMs ASC")
    fun observeAll(): Flow<List<AddonEntity>>

    @Query("SELECT * FROM addons WHERE enabled = 1 ORDER BY priority ASC")
    suspend fun getEnabled(): List<AddonEntity>

    @Query("SELECT * FROM addons ORDER BY priority ASC")
    suspend fun getAll(): List<AddonEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(addon: AddonEntity)

    @Query("UPDATE addons SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: String, enabled: Boolean)

    @Query("DELETE FROM addons WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface ProviderHealthDao {
    @Query("SELECT * FROM provider_health")
    suspend fun getAll(): List<ProviderHealthEntity>

    @Query("SELECT * FROM provider_health WHERE providerId = :providerId LIMIT 1")
    suspend fun get(providerId: String): ProviderHealthEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ProviderHealthEntity)
}

@Dao
interface DownloadRecordDao {
    @Query("SELECT * FROM downloads WHERE profileId = :profileId ORDER BY createdAtEpochMs DESC")
    fun observeForProfile(profileId: String): Flow<List<DownloadRecordEntity>>

    @Query("SELECT * FROM downloads WHERE downloadId = :downloadId LIMIT 1")
    suspend fun get(downloadId: String): DownloadRecordEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(record: DownloadRecordEntity)

    @Query("DELETE FROM downloads WHERE downloadId = :downloadId")
    suspend fun delete(downloadId: String)
}

@Dao
interface SearchHistoryDao {
    @Query("SELECT * FROM search_history WHERE profileId = :profileId ORDER BY searchedAtEpochMs DESC LIMIT 12")
    fun observeRecent(profileId: String): Flow<List<SearchHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: SearchHistoryEntity)

    @Query("DELETE FROM search_history WHERE profileId = :profileId")
    suspend fun clearForProfile(profileId: String)
}

@Dao
interface CrossIdDao {
    @Query("SELECT * FROM cross_id_cache WHERE anilistId = :anilistId LIMIT 1")
    suspend fun findByAnilist(anilistId: Int): CrossIdEntity?

    @Query("SELECT * FROM cross_id_cache WHERE imdbId = :imdbId LIMIT 1")
    suspend fun findByImdb(imdbId: String): CrossIdEntity?

    @Query("SELECT * FROM cross_id_cache WHERE tmdbId = :tmdbId LIMIT 1")
    suspend fun findByTmdb(tmdbId: Int): CrossIdEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<CrossIdEntity>)

    @Query("SELECT COUNT(*) FROM cross_id_cache")
    suspend fun count(): Int
}
