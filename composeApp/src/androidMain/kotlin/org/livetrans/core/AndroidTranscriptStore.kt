package org.livetrans.core

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val SPEAKER_SCHEMA_VERSION = 3
private const val DATABASE_VERSION = SPEAKER_SCHEMA_VERSION
private const val ID_COLUMN = 0
private const val LANGUAGE_COLUMN = 1
private const val TEXT_COLUMN = 2
private const val STARTED_AT_COLUMN = 3
private const val ENDED_AT_COLUMN = 4
private const val TRANSLATION_COLUMN = 5
private const val TRANSLATION_LANGUAGE_COLUMN = 6
private const val SPEAKER_COLUMN = 7

class AndroidTranscriptStore(context: Context) :
    SQLiteOpenHelper(context, "transcripts.db", null, DATABASE_VERSION),
    TranscriptStore {
    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(
            "CREATE TABLE transcript_segments (" +
                "id TEXT PRIMARY KEY NOT NULL, language_tag TEXT NOT NULL, text TEXT NOT NULL, " +
                "started_at INTEGER NOT NULL, ended_at INTEGER NOT NULL, " +
                "translation_text TEXT, translation_language_tag TEXT, speaker_id TEXT)",
        )
        database.execSQL("CREATE INDEX transcript_segments_started_at ON transcript_segments(started_at)")
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            database.execSQL("ALTER TABLE transcript_segments ADD COLUMN translation_text TEXT")
            database.execSQL("ALTER TABLE transcript_segments ADD COLUMN translation_language_tag TEXT")
        }
        if (oldVersion < SPEAKER_SCHEMA_VERSION) {
            database.execSQL("ALTER TABLE transcript_segments ADD COLUMN speaker_id TEXT")
        }
    }

    override suspend fun append(segment: TranscriptSegment) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", segment.id)
            put("language_tag", segment.languageTag)
            put("text", segment.text)
            put("started_at", segment.startedAtMillis)
            put("ended_at", segment.endedAtMillis)
            put("translation_text", segment.translationText)
            put("translation_language_tag", segment.translationLanguageTag)
            put("speaker_id", segment.speakerId)
        }
        writableDatabase.insertOrThrow("transcript_segments", null, values)
        Unit
    }

    suspend fun update(segment: TranscriptSegment): Boolean = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", segment.id)
            put("language_tag", segment.languageTag)
            put("text", segment.text)
            put("started_at", segment.startedAtMillis)
            put("ended_at", segment.endedAtMillis)
            put("translation_text", segment.translationText)
            put("translation_language_tag", segment.translationLanguageTag)
            put("speaker_id", segment.speakerId)
        }
        writableDatabase.update("transcript_segments", values, "id = ?", arrayOf(segment.id)) > 0
    }

    suspend fun loadAll(): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        readableDatabase.query(
            "transcript_segments",
            arrayOf(
                "id",
                "language_tag",
                "text",
                "started_at",
                "ended_at",
                "translation_text",
                "translation_language_tag",
                "speaker_id",
            ),
            null,
            null,
            null,
            null,
            "started_at DESC",
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(
                        TranscriptSegment(
                            id = cursor.getString(ID_COLUMN),
                            languageTag = cursor.getString(LANGUAGE_COLUMN),
                            text = cursor.getString(TEXT_COLUMN),
                            startedAtMillis = cursor.getLong(STARTED_AT_COLUMN),
                            endedAtMillis = cursor.getLong(ENDED_AT_COLUMN),
                            translationText = cursor.getString(TRANSLATION_COLUMN),
                            translationLanguageTag = cursor.getString(TRANSLATION_LANGUAGE_COLUMN),
                            speakerId = cursor.getString(SPEAKER_COLUMN),
                        ),
                    )
                }
            }
        }
    }

    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        writableDatabase.delete("transcript_segments", null, null)
        Unit
    }
}
