package com.mitra.assistant

import com.mitra.assistant.ai.LocalIntentParser
import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.Direction
import com.mitra.assistant.data.ScrollDirection
import com.mitra.assistant.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalIntentParserTest {

    @Test
    fun parsesEnglishExamples() {
        assertEquals(CommandIntent.OpenApp("YouTube"), LocalIntentParser.parse("Open YouTube."))
        assertEquals(CommandIntent.OpenApp("WhatsApp"), LocalIntentParser.parse("Open WhatsApp."))
        assertEquals(CommandIntent.AdjustVolume(Direction.UP), LocalIntentParser.parse("Increase volume."))
        assertEquals(CommandIntent.AdjustBrightness(Direction.DOWN), LocalIntentParser.parse("Decrease brightness."))
        assertEquals(CommandIntent.Scroll(ScrollDirection.DOWN), LocalIntentParser.parse("Scroll down."))
        assertEquals(CommandIntent.NavigateBack, LocalIntentParser.parse("Go back."))
        assertEquals(CommandIntent.TakeScreenshot, LocalIntentParser.parse("Take a screenshot."))
        assertEquals(
            CommandIntent.SearchWeb("artificial intelligence", SearchEngine.GOOGLE),
            LocalIntentParser.parse("Search Google for artificial intelligence.")
        )
        assertEquals(CommandIntent.TellTime(false), LocalIntentParser.parse("Tell me the time."))
    }

    @Test
    fun parsesTeluguAndMixedExamples() {
        assertEquals(CommandIntent.OpenApp("YouTube"), LocalIntentParser.parse("YouTube ఓపెన్ చెయ్."))
        assertEquals(CommandIntent.OpenApp("WhatsApp"), LocalIntentParser.parse("WhatsApp ఓపెన్ చెయ్."))
        assertEquals(CommandIntent.AdjustVolume(Direction.UP), LocalIntentParser.parse("Volume పెంచు."))
        assertEquals(CommandIntent.AdjustBrightness(Direction.DOWN), LocalIntentParser.parse("Brightness తగ్గించు."))
        assertEquals(CommandIntent.Scroll(ScrollDirection.DOWN), LocalIntentParser.parse("కిందికి స్క్రోల్ చెయ్."))
        assertEquals(CommandIntent.NavigateBack, LocalIntentParser.parse("వెనక్కి వెళ్ళు."))
        assertEquals(
            CommandIntent.SearchWeb("AI", SearchEngine.GOOGLE),
            LocalIntentParser.parse("Google లో AI గురించి సెర్చ్ చెయ్.")
        )
    }

    @Test
    fun parsesAlarmAndTimer() {
        val alarm = LocalIntentParser.parse("Set an alarm for 7:30 pm") as CommandIntent.SetAlarm
        assertEquals(19, alarm.hour)
        assertEquals(30, alarm.minute)

        val vagueAlarm = LocalIntentParser.parse("Set an alarm")
        assertTrue(vagueAlarm is CommandIntent.Unclear)

        val timer = LocalIntentParser.parse("Set timer for 5 minutes") as CommandIntent.SetTimer
        assertEquals(300, timer.seconds)
    }

    @Test
    fun parsesSensitiveCommandsForSafetyGating() {
        assertTrue(LocalIntentParser.parse("Pay 500 to Ravi") is CommandIntent.PaymentAction)
        assertTrue(LocalIntentParser.parse("Delete this photo") is CommandIntent.DeleteAction)
        assertTrue(LocalIntentParser.parse("Reply to Grace: Tuesday at 10 works") is CommandIntent.SendMessage)
        assertTrue(LocalIntentParser.parse("Call Mom") is CommandIntent.MakeCall)
    }

    @Test
    fun delegatesOpenEndedQuestionsToAiProvider() {
        val intent = LocalIntentParser.parse("Explain quantum computing in simple words")
        assertTrue(intent is CommandIntent.AskAiProvider)
    }

    @Test
    fun asksClarificationOnAmbiguousCommands() {
        assertTrue(LocalIntentParser.parse("open") is CommandIntent.Unclear)
        assertTrue(LocalIntentParser.parse("scroll") is CommandIntent.Unclear)
    }
}
