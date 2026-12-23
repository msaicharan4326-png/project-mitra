package com.mitra.assistant

import com.mitra.assistant.ai.LanguageDetector
import com.mitra.assistant.data.SpokenLanguage
import org.junit.Assert.assertEquals
import org.junit.Test

class LanguageDetectorTest {

    @Test
    fun detectsPureEnglish() {
        assertEquals(SpokenLanguage.ENGLISH, LanguageDetector.detect("Open YouTube and increase volume"))
    }

    @Test
    fun detectsPureTeluguScript() {
        assertEquals(SpokenLanguage.TELUGU, LanguageDetector.detect("కిందికి స్క్రోల్ చెయ్"))
    }

    @Test
    fun detectsMixedTeluguScriptAndEnglish() {
        assertEquals(SpokenLanguage.MIXED, LanguageDetector.detect("YouTube ఓపెన్ చెయ్"))
        assertEquals(SpokenLanguage.MIXED, LanguageDetector.detect("Google లో AI గురించి సెర్చ్ చెయ్"))
    }

    @Test
    fun detectsTenglish() {
        assertEquals(SpokenLanguage.MIXED, LanguageDetector.detect("Volume penchu"))
        assertEquals(SpokenLanguage.MIXED, LanguageDetector.detect("Brightness tagginchu chey"))
    }

    @Test
    fun mapsBcp47Codes() {
        assertEquals("te-IN", LanguageDetector.bcp47For(SpokenLanguage.TELUGU))
        assertEquals("en-IN", LanguageDetector.bcp47For(SpokenLanguage.ENGLISH))
        assertEquals("en-IN", LanguageDetector.bcp47For(SpokenLanguage.MIXED))
    }
}
