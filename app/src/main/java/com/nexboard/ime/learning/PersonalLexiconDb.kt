package com.nexboard.ime.learning

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LearnedWord(
    val word: String,
    val freq: Int,
    val lastUsed: Long
)

data class LearnedBigram(
    val prevWord: String,
    val nextWord: String,
    val freq: Int
)

/**
 * Lightweight local SQLite database that automatically learns the user's vocabulary
 * and next-word writing patterns (bigrams) for instant personalized suggestions.
 */
class PersonalLexiconDb(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE words (
                word TEXT PRIMARY KEY,
                word_lower TEXT NOT NULL,
                freq INTEGER NOT NULL DEFAULT 1,
                last_used INTEGER NOT NULL
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_words_lower ON words(word_lower)")

        db.execSQL(
            """
            CREATE TABLE bigrams (
                prev_lower TEXT NOT NULL,
                next_word TEXT NOT NULL,
                freq INTEGER NOT NULL DEFAULT 1,
                PRIMARY KEY (prev_lower, next_word)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_bigrams_prev ON bigrams(prev_lower)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Future migrations
    }

    fun recordWord(word: String, previousWord: String? = null) {
        val clean = word.trim()
        if (clean.length < 2 || clean.length > 40) return
        val now = System.currentTimeMillis()
        val db = writableDatabase

        db.execSQL(
            """
            INSERT INTO words(word, word_lower, freq, last_used)
            VALUES (?, ?, 1, ?)
            ON CONFLICT(word) DO UPDATE SET
                freq = freq + 1,
                last_used = excluded.last_used
            """.trimIndent(),
            arrayOf<Any>(clean, clean.lowercase(), now)
        )

        val prevClean = previousWord?.trim()
        if (!prevClean.isNullOrEmpty() && prevClean.length >= 2) {
            db.execSQL(
                """
                INSERT INTO bigrams(prev_lower, next_word, freq)
                VALUES (?, ?, 1)
                ON CONFLICT(prev_lower, next_word) DO UPDATE SET
                    freq = freq + 1
                """.trimIndent(),
                arrayOf(prevClean.lowercase(), clean)
            )
        }
    }

    fun recordSentence(text: String) {
        val tokens = text.split(Regex("[\\s,।.!?;:]+")).filter { it.length >= 2 }
        var prev: String? = null
        for (tok in tokens) {
            recordWord(tok, prev)
            prev = tok
        }
    }

    fun suggestByPrefix(prefix: String, limit: Int = 5): List<String> {
        val p = prefix.trim().lowercase()
        if (p.isEmpty()) return emptyList()
        val list = mutableListOf<String>()
        readableDatabase.rawQuery(
            """
            SELECT word FROM words
            WHERE word_lower LIKE ?
            ORDER BY freq DESC, last_used DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf("$p%", limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(c.getString(0))
            }
        }
        return list
    }

    fun suggestNextWords(previousWord: String, limit: Int = 5): List<String> {
        val prev = previousWord.trim().lowercase()
        if (prev.isEmpty()) return emptyList()
        val list = mutableListOf<String>()
        readableDatabase.rawQuery(
            """
            SELECT next_word FROM bigrams
            WHERE prev_lower = ?
            ORDER BY freq DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(prev, limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(c.getString(0))
            }
        }
        return list
    }

    fun getAllWords(): List<LearnedWord> {
        val list = mutableListOf<LearnedWord>()
        readableDatabase.rawQuery(
            "SELECT word, freq, last_used FROM words ORDER BY freq DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(LearnedWord(c.getString(0), c.getInt(1), c.getLong(2)))
            }
        }
        return list
    }

    fun getAllBigrams(): List<LearnedBigram> {
        val list = mutableListOf<LearnedBigram>()
        readableDatabase.rawQuery(
            "SELECT prev_lower, next_word, freq FROM bigrams ORDER BY freq DESC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(LearnedBigram(c.getString(0), c.getString(1), c.getInt(2)))
            }
        }
        return list
    }

    fun importData(words: List<LearnedWord>, bigrams: List<LearnedBigram>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (w in words) {
                val cv = ContentValues().apply {
                    put("word", w.word)
                    put("word_lower", w.word.lowercase())
                    put("freq", w.freq)
                    put("last_used", w.lastUsed)
                }
                db.insertWithOnConflict("words", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            for (b in bigrams) {
                val cv = ContentValues().apply {
                    put("prev_lower", b.prevWord.lowercase())
                    put("next_word", b.nextWord)
                    put("freq", b.freq)
                }
                db.insertWithOnConflict("bigrams", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getCounts(): Pair<Int, Int> {
        var wordsCount = 0
        var bigramsCount = 0
        readableDatabase.rawQuery("SELECT COUNT(*) FROM words", null).use {
            if (it.moveToFirst()) wordsCount = it.getInt(0)
        }
        readableDatabase.rawQuery("SELECT COUNT(*) FROM bigrams", null).use {
            if (it.moveToFirst()) bigramsCount = it.getInt(0)
        }
        return Pair(wordsCount, bigramsCount)
    }

    fun clearAll() {
        writableDatabase.delete("words", null, null)
        writableDatabase.delete("bigrams", null, null)
    }

    companion object {
        private const val DB_NAME = "nexboard_lexicon.db"
        private const val DB_VERSION = 1
    }
}
