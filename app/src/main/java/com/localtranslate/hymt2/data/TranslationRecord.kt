package com.localtranslate.hymt2.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "translation_history",
    indices = [Index(value = ["createdAtMillis"]),
        Index(name = "index_history_lookup", value = ["engineKey","sourceLanguage","targetLanguage","sourceHash","createdAtMillis"]) ],
)
data class TranslationRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sourceText: String,
    val sourceLanguage: String? = null,
    val targetLanguage: String,
    val translatedText: String,
    @androidx.room.ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
    val engineKey: String? = null,
    val segments: String? = null,
    val sourceHash: Int? = sourceText.hashCode(),
    val createdAtMillis: Long = System.currentTimeMillis(),
)
