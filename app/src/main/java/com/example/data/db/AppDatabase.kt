package com.example.data.db

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

// --- 1. Entities ---

@Entity(tableName = "read_text_history")
data class ReadTextRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateAdded: Long = System.currentTimeMillis(),
    val originalText: String,
    val sentiment: String,
    val pitch: Float,
    val speechRate: Float,
    val vibeColor: String,
    val emoji: String,
    val explanation: String
)

@Entity(tableName = "environment_scan_history")
data class EnvironmentScanRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateAdded: Long = System.currentTimeMillis(),
    val detectedText: String,
    val objectsFound: String, // Stored as comma-separated or JSON list
    val environmentVibe: String,
    val meaningBreakdown: String,
    val suggestedAction: String,
    val imagePresetName: String // E.g., "Live Camera" or name of the preset used
)

@Entity(tableName = "downloaded_novels")
data class DownloadedNovelRecord(
    @PrimaryKey val novelId: String,
    val dateDownloaded: Long = System.currentTimeMillis()
)

@Entity(tableName = "short_notes")
data class ShortNoteRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateCreated: Long = System.currentTimeMillis(),
    val title: String,
    val content: String,
    val isImportant: Boolean = false,
    val remembers: Boolean = false,
    val reminderDateString: String = ""
)

@Entity(tableName = "english_translations")
data class TranslationRecord(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val dateCreated: Long = System.currentTimeMillis(),
    val originalText: String,
    val translatedText: String,
    val detectedLanguage: String = "Unknown"
)

// --- 2. DAOs ---

@Dao
interface HistoryDao {
    @Query("SELECT * FROM read_text_history ORDER BY dateAdded DESC")
    fun getReadTextHistory(): Flow<List<ReadTextRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReadText(record: ReadTextRecord)

    @Query("DELETE FROM read_text_history WHERE id = :id")
    suspend fun deleteReadText(id: Int)

    @Query("DELETE FROM read_text_history")
    suspend fun clearReadTextHistory()

    @Query("SELECT * FROM environment_scan_history ORDER BY dateAdded DESC")
    fun getEnvironmentScanHistory(): Flow<List<EnvironmentScanRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnvironmentScan(record: EnvironmentScanRecord)

    @Query("DELETE FROM environment_scan_history WHERE id = :id")
    suspend fun deleteEnvironmentScan(id: Int)

    @Query("DELETE FROM environment_scan_history")
    suspend fun clearEnvironmentScanHistory()

    @Query("SELECT * FROM downloaded_novels ORDER BY dateDownloaded DESC")
    fun getDownloadedNovels(): Flow<List<DownloadedNovelRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDownloadedNovel(record: DownloadedNovelRecord)

    @Query("DELETE FROM downloaded_novels WHERE novelId = :novelId")
    suspend fun deleteDownloadedNovel(novelId: String)

    @Query("DELETE FROM downloaded_novels")
    suspend fun clearDownloadedNovels()

    @Query("SELECT * FROM short_notes ORDER BY dateCreated DESC")
    fun getShortNotes(): Flow<List<ShortNoteRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertShortNote(record: ShortNoteRecord)

    @Query("DELETE FROM short_notes WHERE id = :id")
    suspend fun deleteShortNote(id: Int)

    @Query("DELETE FROM short_notes")
    suspend fun clearShortNotes()

    @Query("SELECT * FROM english_translations ORDER BY dateCreated DESC")
    fun getTranslationHistory(): Flow<List<TranslationRecord>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranslation(record: TranslationRecord)

    @Query("DELETE FROM english_translations WHERE id = :id")
    suspend fun deleteTranslation(id: Int)

    @Query("DELETE FROM english_translations")
    suspend fun clearTranslationHistory()
}

// --- 3. Database ---

@Database(entities = [ReadTextRecord::class, EnvironmentScanRecord::class, DownloadedNovelRecord::class, ShortNoteRecord::class, TranslationRecord::class], version = 4, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun historyDao(): HistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "don_text_database"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

// --- 4. Repository Pattern ---

class HistoryRepository(private val historyDao: HistoryDao) {
    val readTextHistory: Flow<List<ReadTextRecord>> = historyDao.getReadTextHistory()
    val environmentScanHistory: Flow<List<EnvironmentScanRecord>> = historyDao.getEnvironmentScanHistory()
    val downloadedNovels: Flow<List<DownloadedNovelRecord>> = historyDao.getDownloadedNovels()
    val shortNotes: Flow<List<ShortNoteRecord>> = historyDao.getShortNotes()
    val translationHistory: Flow<List<TranslationRecord>> = historyDao.getTranslationHistory()

    suspend fun insertReadText(record: ReadTextRecord) {
        historyDao.insertReadText(record)
    }

    suspend fun deleteReadText(id: Int) {
        historyDao.deleteReadText(id)
    }

    suspend fun clearReadTextHistory() {
        historyDao.clearReadTextHistory()
    }

    suspend fun insertEnvironmentScan(record: EnvironmentScanRecord) {
        historyDao.insertEnvironmentScan(record)
    }

    suspend fun deleteEnvironmentScan(id: Int) {
        historyDao.deleteEnvironmentScan(id)
    }

    suspend fun clearEnvironmentScanHistory() {
        historyDao.clearEnvironmentScanHistory()
    }

    suspend fun insertDownloadedNovel(record: DownloadedNovelRecord) {
        historyDao.insertDownloadedNovel(record)
    }

    suspend fun deleteDownloadedNovel(novelId: String) {
        historyDao.deleteDownloadedNovel(novelId)
    }

    suspend fun clearDownloadedNovels() {
        historyDao.clearDownloadedNovels()
    }

    suspend fun insertShortNote(record: ShortNoteRecord) {
        historyDao.insertShortNote(record)
    }

    suspend fun deleteShortNote(id: Int) {
        historyDao.deleteShortNote(id)
    }

    suspend fun clearShortNotes() {
        historyDao.clearShortNotes()
    }

    suspend fun insertTranslation(record: TranslationRecord) {
        historyDao.insertTranslation(record)
    }

    suspend fun deleteTranslation(id: Int) {
        historyDao.deleteTranslation(id)
    }

    suspend fun clearTranslationHistory() {
        historyDao.clearTranslationHistory()
    }
}
