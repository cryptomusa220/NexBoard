package com.nexboard.ime.phonetic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BanglaPhoneticEngineTest {
    @Test fun commonWordsUseDictionaryCandidates() {
        val words = listOf("ami", "bangla", "likhi")
        val expected = listOf("আমি", "বাংলা", "লিখি")

        assertEquals(expected, words.map { BanglaPhoneticEngine.candidates(it).first() })
        assertEquals("আমি", BanglaPhoneticEngine.candidates("AMI").first())
    }

    @Test fun suggestionsIncludeRawEnglishAsFallback() {
        val candidates = BanglaPhoneticEngine.candidates("ami")

        assertTrue(candidates.contains("ami"))
        assertEquals(candidates.distinct(), candidates)
    }

    @Test fun emptyInputDoesNotProduceSuggestions() {
        assertTrue(BanglaPhoneticEngine.candidates("").isEmpty())
        assertTrue(BanglaPhoneticEngine.candidates("   ").isEmpty())
        assertEquals("", BanglaPhoneticEngine.transliterate(""))
    }

    @Test fun convertsDigitsAndPunctuation() {
        assertEquals("১২৩।", BanglaPhoneticEngine.transliterate("123."))
    }

    @Test fun recognizesConsonantClusters() {
        assertEquals("কিন্তু", BanglaPhoneticEngine.transliterate("kintu"))
    }
}
