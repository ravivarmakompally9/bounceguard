package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.RawSms
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.OffsetDateTime

/**
 * The built-in sample inbox for demo mode (~120 made-up SMS over 90 days for persona Ravi).
 * Lives inside the app only; it is never written to the phone's real SMS inbox.
 */
object DemoInbox {
    @Serializable
    data class Message(val id: Long, val sender: String, val receivedAt: String, val body: String, val label: String)

    @Serializable
    data class File(val persona: String, val today: String, val note: String, val messages: List<Message>)

    private val json = Json { ignoreUnknownKeys = true }

    fun parse(text: String): File = json.decodeFromString(File.serializer(), text)

    fun load(): File {
        val stream = DemoInbox::class.java.getResourceAsStream("/demo/sample_inbox.json")
            ?: error("demo/sample_inbox.json missing from resources")
        return stream.bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }
    }

    fun answerSheetText(): String =
        DemoInbox::class.java.getResourceAsStream("/demo/answer_sheet.json")!!.bufferedReader(Charsets.UTF_8).use { it.readText() }

    fun File.toRawSms(): List<RawSms> = messages.map {
        RawSms(it.id, it.sender, OffsetDateTime.parse(it.receivedAt).toInstant(), it.body)
    }
}
