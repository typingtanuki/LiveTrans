package org.livetrans.core

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val DATABASE_VERSION = 1
private const val ID_COLUMN = 0
private const val LANGUAGE_COLUMN = 1
private const val TEXT_COLUMN = 2
private const val STARTED_AT_COLUMN = 3
private const val ENDED_AT_COLUMN = 4

class AndroidTranscriptStore(context: Context) :
    SQLiteOpenHelper(context, "transcripts.db", null, DATABASE_VERSION),
    TranscriptStore {
    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(
            "CREATE TABLE transcript_segments (" +
                "id TEXT PRIMARY KEY NOT NULL, language_tag TEXT NOT NULL, text TEXT NOT NULL, " +
                "started_at INTEGER NOT NULL, ended_at INTEGER NOT NULL)",
        )
        database.execSQL("CREATE INDEX transcript_segments_started_at ON transcript_segments(started_at)")
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    override suspend fun append(segment: TranscriptSegment) = withContext(Dispatchers.IO) {
        val values = ContentValues().apply {
            put("id", segment.id)
            put("language_tag", segment.languageTag)
            put("text", segment.text)
            put("started_at", segment.startedAtMillis)
            put("ended_at", segment.endedAtMillis)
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
        }
        writableDatabase.update("transcript_segments", values, "id = ?", arrayOf(segment.id)) > 0
    }

    suspend fun loadAll(): List<TranscriptSegment> = withContext(Dispatchers.IO) {
        readableDatabase.query(
            "transcript_segments",
            arrayOf("id", "language_tag", "text", "started_at", "ended_at"),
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
