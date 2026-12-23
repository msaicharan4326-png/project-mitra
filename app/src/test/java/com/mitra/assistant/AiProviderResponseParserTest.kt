package com.mitra.assistant

import com.mitra.assistant.ai.AiProviderClient
import com.mitra.assistant.data.AiProviderType
import com.mitra.assistant.data.CommandIntent
import com.mitra.assistant.data.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiProviderResponseParserTest {

    @Test
    fun extractsGeminiCandidateText() {
        val json = """{"candidates":[{"content":{"parts":[{"text":"{\"intent\":\"open_app\",\"target\":\"Spotify\",\"reply\":\"Opening Spotify.\"}"}]}}]}"""
        val text = AiProviderClient.extractProviderText(AiProviderType.GEMINI, json)
        val parsed = AiProviderClient.parseStructuredResponse(text, "play spotify")
        assertEquals(CommandIntent.OpenApp("Spotify"), parsed.intent)
        assertEquals("Opening Spotify.", parsed.replyText)
    }

    @Test
    fun extractsOpenAiAndOllamaMessageContent() {
        val json = """{"choices":[{"message":{"content":"```json\n{\"intent\":\"search_youtube\",\"text\":\"rain sounds\",\"reply\":\"Searching YouTube.\"}\n```"}}]}"""
        val text = AiProviderClient.extractProviderText(AiProviderType.OPENAI, json)
        val parsed = AiProviderClient.parseStructuredResponse(text, "rain sounds")
        assertEquals(CommandIntent.SearchWeb("rain sounds", SearchEngine.YOUTUBE), parsed.intent)
    }

    @Test
    fun extractsClaudeTextBlock() {
        val json = """{"content":[{"type":"text","text":"{\"intent\":\"reply\",\"reply\":\"Hello! How can I help?\"}"}]}"""
        val text = AiProviderClient.extractProviderText(AiProviderType.CLAUDE, json)
        val parsed = AiProviderClient.parseStructuredResponse(text, "hi")
        assertTrue(parsed.intent is CommandIntent.ReplyOnly)
        assertEquals("Hello! How can I help?", parsed.replyText)
    }
}
