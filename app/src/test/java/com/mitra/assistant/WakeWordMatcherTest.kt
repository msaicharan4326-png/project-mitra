package com.mitra.assistant

import com.mitra.assistant.voice.WakeWordMatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordMatcherTest {

    @Test
    fun detectsEnglishWakeWordAlone() {
        val result = WakeWordMatcher.matchWakeWord("Hey Mitra")
        assertTrue(result.detected)
        assertEquals("", result.trailingCommand)
    }

    @Test
    fun detectsEnglishWakeWordWithInlineCommand() {
        val result = WakeWordMatcher.matchWakeWord("Hey Mitra open YouTube")
        assertTrue(result.detected)
        assertEquals("open YouTube", result.trailingCommand)
    }

    @Test
    fun detectsTeluguWakeWordWithMixedCommand() {
        val result = WakeWordMatcher.matchWakeWord("హే మిత్ర YouTube ఓపెన్ చెయ్")
        assertTrue(result.detected)
        assertEquals("YouTube ఓపెన్ చెయ్", result.trailingCommand)
    }

    @Test
    fun detectsCustomWakePhrase() {
        val result = WakeWordMatcher.matchWakeWord("Jarvis scroll down", "Jarvis")
        assertTrue(result.detected)
        assertEquals("scroll down", result.trailingCommand)
    }

    @Test
    fun rejectsUnrelatedUtterance() {
        val result = WakeWordMatcher.matchWakeWord("What is the weather tomorrow")
        assertFalse(result.detected)
    }

    @Test
    fun detectsStopPhrasesInBothLanguages() {
        assertTrue(WakeWordMatcher.isStopCommand("Stop listening"))
        assertTrue(WakeWordMatcher.isStopCommand("Mitra stop"))
        assertTrue(WakeWordMatcher.isStopCommand("emergency stop"))
        assertTrue(WakeWordMatcher.isStopCommand("ఆపు"))
        assertTrue(WakeWordMatcher.isStopCommand("మిత్ర స్టాప్"))
        assertTrue(WakeWordMatcher.isStopCommand("aapu"))
        assertFalse(WakeWordMatcher.isStopCommand("open YouTube"))
    }
}
