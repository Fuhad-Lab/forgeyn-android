package com.forgeyn.studio

import com.forgeyn.studio.chat.SseParser
import org.junit.Assert.assertEquals

import org.junit.Assert.assertTrue
import org.junit.Test

/** THE CHAT STREAM LAW — the parser must handle the engine's exact frame shapes. */
class SseParserTest {

    @Test
    fun `meta then deltas then done`() {
        val stream = listOf(
            "event: meta\ndata: {\"requestId\":\"r1\",\"route\":\"simple\",\"model\":\"deepseek-flash\"}\n\n",
            "event: delta\ndata: {\"text\":\"Hello\"}\n\n",
            "event: delta\ndata: {\"text\":\" world\"}\n\n",
            "event: done\ndata: {\"messageId\":\"m1\",\"model\":\"deepseek-flash\",\"usage\":{\"inputTokens\":100,\"completionTokens\":5,\"totalTokens\":105},\"durationMs\":900,\"route\":\"simple\"}\n\n",
        )
        val frames = stream.flatMap { SseParser.feed("", it).first }
        assertEquals(4, frames.size)
        val meta = frames[0] as SseParser.Frame.Meta
        assertEquals("simple", meta.route)
        assertEquals("deepseek-flash", meta.model)
        val d1 = frames[1] as SseParser.Frame.Delta
        val d2 = frames[2] as SseParser.Frame.Delta
        assertEquals("Hello world", d1.text + d2.text)
        val done = frames[3] as SseParser.Frame.Done
        assertEquals(100L, done.inputTokens)
        assertEquals(5L, done.completionTokens)
        assertTrue(done.name in SseParser.settles)
    }

    @Test
    fun `keepalives are ignored`() {
        val (frames, rest) = SseParser.feed("", ": ping\n\n: ping\n\n")
        assertTrue(frames.all { it is SseParser.Frame.Ignored })
        assertEquals("", rest)
    }

    @Test
    fun `chunk splitting never splits a frame`() {
        // A frame arriving in 3 network chunks.
        val frame = "event: delta\ndata: {\"text\":\"partial\"}\n\n"
        val (f1, r1) = SseParser.feed("", frame.substring(0, 9))
        assertEquals(0, f1.size)
        val (f2, r2) = SseParser.feed(r1, frame.substring(9, 20))
        assertEquals(0, f2.size)
        val (f3, _) = SseParser.feed(r2, frame.substring(20))
        assertEquals(1, f3.size)
        assertEquals("partial", (f3[0] as SseParser.Frame.Delta).text)
    }

    @Test
    fun `error frames carry the platform's code and message`() {
        val (frames, _) = SseParser.feed("", "event: error\ndata: {\"code\":\"credits_exhausted\",\"message\":\"Your Forgeyn credits are exhausted.\"}\n\n")
        val err = frames[0] as SseParser.Frame.Error
        assertEquals("credits_exhausted", err.code)
        assertTrue(err.name in SseParser.settles)
    }

    @Test
    fun `question frames parse the options`() {
        val (frames, _) = SseParser.feed(
            "",
            "event: question\ndata: {\"question\":\"Which stack?\",\"options\":[\"Web\",\"Mobile\"],\"callId\":\"c1\"}\n\n",
        )
        val q = frames[0] as SseParser.Frame.Question
        assertEquals(listOf("Web", "Mobile"), q.options)
        assertEquals("Which stack?", q.question)
    }

    @Test
    fun `media frames carry the url`() {
        val (frames, _) = SseParser.feed("", "event: media\ndata: {\"kind\":\"image\",\"url\":\"https://x/img.png\",\"mediaId\":\"m\"}\n\n")
        val m = frames[0] as SseParser.Frame.Media
        assertEquals("image", m.kind)
        assertEquals("https://x/img.png", m.url)
    }

    @Test
    fun `multiple data lines join with newline`() {
        val (frames, _) = SseParser.feed("", "event: delta\ndata: {\"text\":\ndata: \"two lines\"}\n\n")
        // The joined data must parse back to one JSON object.
        assertTrue(frames[0] is SseParser.Frame.Delta)
    }

    @Test
    fun `malformed data never kills the stream`() {
        val (frames, _) = SseParser.feed("", "event: delta\ndata: {not json\n\n")
        assertTrue(frames[0] is SseParser.Frame.Ignored)
    }
}
