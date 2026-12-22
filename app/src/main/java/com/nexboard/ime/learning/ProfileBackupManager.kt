package com.nexboard.ime.learning

import com.nexboard.ime.prefs.KeyboardPrefs
import org.json.JSONArray
import org.json.JSONObject

/**
 * Exports and imports the user's entire writing profile (learned words, next-word bigrams,
 * custom writing instructions, theme, and model preferences) as a single portable .json file.
 */
object ProfileBackupManager {

    fun exportToJson(prefs: KeyboardPrefs, db: PersonalLexiconDb): String {
        val root = JSONObject()
        root.put("format", "nexboard_profile_v1")
        root.put("exportedAt", System.currentTimeMillis())

        val settings = JSONObject().apply {
            put("writingInstructions", prefs.writingInstructions)
            put("primaryModel", prefs.primaryModel)
            put("backupModel", prefs.backupModel)
            put("themeId", prefs.themeId)
            put("showNumberRow", prefs.showNumberRow)
            put("hapticEnabled", prefs.hapticEnabled)
            put("autoLearnEnabled", prefs.autoLearnEnabled)
        }
        root.put("settings", settings)

        val wordsArr = JSONArray()
        for (w in db.getAllWords()) {
            wordsArr.put(JSONObject().apply {
                put("w", w.word)
                put("f", w.freq)
                put("t", w.lastUsed)
            })
        }
        root.put("words", wordsArr)

        val bigramsArr = JSONArray()
        for (b in db.getAllBigrams()) {
            bigramsArr.put(JSONObject().apply {
                put("p", b.prevWord)
                put("n", b.nextWord)
                put("f", b.freq)
            })
        }
        root.put("bigrams", bigramsArr)

        return root.toString(2)
    }

    fun importFromJson(jsonText: String, prefs: KeyboardPrefs, db: PersonalLexiconDb): Pair<Int, Int> {
        val root = JSONObject(jsonText)

        root.optJSONObject("settings")?.let { s ->
            if (s.has("writingInstructions")) prefs.writingInstructions = s.optString("writingInstructions", "")
            if (s.has("primaryModel")) prefs.primaryModel = s.optString("primaryModel", KeyboardPrefs.DEFAULT_PRIMARY_MODEL)
            if (s.has("backupModel")) prefs.backupModel = s.optString("backupModel", KeyboardPrefs.DEFAULT_BACKUP_MODEL)
            if (s.has("themeId")) prefs.themeId = s.optString("themeId", "gboard_dark")
            if (s.has("showNumberRow")) prefs.showNumberRow = s.optBoolean("showNumberRow", true)
            if (s.has("hapticEnabled")) prefs.hapticEnabled = s.optBoolean("hapticEnabled", true)
            if (s.has("autoLearnEnabled")) prefs.autoLearnEnabled = s.optBoolean("autoLearnEnabled", true)
        }

        val words = mutableListOf<LearnedWord>()
        val wordsArr = root.optJSONArray("words")
        if (wordsArr != null) {
            for (i in 0 until wordsArr.length()) {
                val obj = wordsArr.getJSONObject(i)
                val w = obj.optString("w", "")
                if (w.isNotBlank()) {
                    words.add(
                        LearnedWord(
                            word = w,
                            freq = obj.optInt("f", 1),
                            lastUsed = obj.optLong("t", System.currentTimeMillis())
                        )
                    )
                }
            }
        }

        val bigrams = mutableListOf<LearnedBigram>()
        val bigramsArr = root.optJSONArray("bigrams")
        if (bigramsArr != null) {
            for (i in 0 until bigramsArr.length()) {
                val obj = bigramsArr.getJSONObject(i)
                val p = obj.optString("p", "")
                val n = obj.optString("n", "")
                if (p.isNotBlank() && n.isNotBlank()) {
                    bigrams.add(LearnedBigram(p, n, obj.optInt("f", 1)))
                }
            }
        }

        db.importData(words, bigrams)
        return Pair(words.size, bigrams.size)
    }
}
