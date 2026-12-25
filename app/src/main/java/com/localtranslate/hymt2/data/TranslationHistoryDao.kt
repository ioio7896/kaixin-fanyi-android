package com.localtranslate.hymt2.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface TranslationHistoryDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(record: TranslationRecord)

    @Delete
    suspend fun delete(record: TranslationRecord)

    @Query("""SELECT * FROM translation_history WHERE (:favorites = 0 OR favorite = 1)
        AND (:query = '' OR instr(lower(sourceText),lower(:query)) > 0
            OR instr(lower(translatedText),lower(:query)) > 0)
        ORDER BY createdAtMillis DESC, id DESC LIMIT :limit""")
    fun search(query: String, favorites: Boolean, limit: Int): Flow<List<TranslationRecord>>

    @Query("UPDATE translation_history SET favorite = :value WHERE id = :id")
    suspend fun favorite(id: Long, value: Boolean)

    @Query("""SELECT * FROM translation_history WHERE sourceHash = :hash AND sourceText = :text
        AND sourceLanguage = :source AND targetLanguage = :target AND engineKey = :key
        ORDER BY createdAtMillis DESC, id DESC LIMIT 1""")
    suspend fun cached(text: String, source: String, target: String, key: String, hash: Int): TranslationRecord?

    @Query("DELETE FROM translation_history")
    suspend fun clear()
}
