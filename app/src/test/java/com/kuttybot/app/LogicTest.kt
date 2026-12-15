package com.kuttybot.app

import com.kuttybot.app.agent.Reminder
import com.kuttybot.app.brain.Action
import com.kuttybot.app.brain.AiError
import com.kuttybot.app.brain.AiModels
import com.kuttybot.app.brain.AiTier
import com.kuttybot.app.brain.AiTags
import com.kuttybot.app.brain.ApiError
import com.kuttybot.app.brain.aiErrorOf
import com.kuttybot.app.brain.Moves
import com.kuttybot.app.i18n.Lang
import com.kuttybot.app.program.Block
import com.kuttybot.app.program.ProgramCodec
import com.kuttybot.app.program.Step
import com.kuttybot.app.robot.Protocol
import com.kuttybot.app.voice.BeatDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.Locale

class ProtocolTest {
    @Test fun telemetry() {
        val t = Protocol.parseTelemetry("T,1,2.5,0.3,0.12,7.80,3", 42)!!
        assertEquals(1, t.state); assertEquals(2.5f, t.tilt, 0.001f); assertEquals(7.8f, t.vbat, 0.001f)
        assertEquals(3, t.falls); assertEquals(42L, t.at); assertEquals(70, t.batteryPct)
        assertNull(Protocol.parseTelemetry("I,1,2", 0))
        assertNull(Protocol.parseTelemetry("T,1,2", 0))
    }

    @Test fun infoFromBothFirmwareVersions() {
        val v2 = Protocol.parseInfo("I,0.4000,0.00180,10.00,2.00,-9.00,1,0,1,1,2.0.0,2")!!
        assertEquals("2.0.0", v2.firmware); assertEquals(2, v2.protocol); assertTrue(v2.calibrated); assertEquals(1, v2.invR)
        val v1 = Protocol.parseInfo("I,0.4000,0.00180,10.00,2.00,-9.00,0,0,1,1")!!
        assertNull(v1.firmware); assertEquals(1, v1.protocol); assertFalse(v1.calibrated)
    }

    @Test fun commands() {
        assertEquals("D,0.50,-1.00", Protocol.drive(0.5f, -2f))
        assertEquals("P,0.4000,0.00180,10.00,2.00", Protocol.gains(0.4f, 0.0018f, 10f, 2f))
    }

    @Test fun ownerCodes() {
        val c = Protocol.newOwnerCode()
        assertEquals(8, c.length)
        assertTrue(c.none { it in "01OIL" })
        assertTrue(Protocol.isValidOwnerCode(c))
        assertFalse(Protocol.isValidOwnerCode("abc"))
    }

    @Test fun versions() {
        assertTrue(Protocol.versionNumber("2.0.0") > Protocol.versionNumber("1.9.9"))
        assertTrue(Protocol.versionNumber("2.0.1") > Protocol.versionNumber("2.0.0"))
        assertEquals(0, Protocol.versionNumber(null))
    }
}

class AiTagsTest {
    @Test fun tagIsActedOnAndNotSpoken() {
        val (text, actions) = AiTags.extract("Okay, let's dance! [trick:dance]")
        assertEquals("Okay, let's dance!", text)
        assertEquals(listOf(Action.Trick("dance")), actions)
    }

    @Test fun moveAndTimer() {
        assertEquals(listOf(Moves.FORWARD), AiTags.extract("[move:forward] Going").second)
        assertEquals(listOf(Action.Timer(180)), AiTags.extract("Sure [timer:500]").second)
    }

    @Test fun unknownTagsAreDroppedQuietly() {
        val (text, actions) = AiTags.extract("Boom [trick:explode]")
        assertEquals("Boom", text)
        assertTrue(actions.isEmpty())
    }

    @Test fun errorsSayWhatToFix() {
        assertEquals(AiError.KEY, aiErrorOf(ApiError(400, "{\"message\": \"API key not valid. Please pass a valid API key.\"}")))
        assertEquals(AiError.KEY, aiErrorOf(ApiError(403, "")))
        assertEquals(AiError.MODEL, aiErrorOf(ApiError(404, "models/gemini-2.5-flash is no longer available")))
        assertEquals(AiError.BUSY, aiErrorOf(ApiError(503, "high demand")))
        assertEquals(AiError.BUSY, aiErrorOf(ApiError(429, "quota")))
        assertEquals(AiError.NETWORK, aiErrorOf(java.net.UnknownHostException("no internet")))
        assertEquals(AiError.BUSY, aiErrorOf(java.net.SocketTimeoutException("slow model")))
    }

    @Test fun everyTierEndsOnTheFastModel() {
        AiTier.entries.forEach { t ->
            assertEquals("gemini-flash-lite-latest", AiModels.gemini.getValue(t).let { if (t == AiTier.FAST) it.first() else it.last() })
            assertTrue(AiModels.claude.getValue(t).startsWith("claude-"))
        }
        assertTrue(AiModels.quickThinking("gemini-flash-lite-latest"))
        assertTrue(AiModels.quickThinking("gemini-3-flash-preview"))
        assertFalse(AiModels.quickThinking("gemini-pro-latest"))
        assertFalse(AiModels.quickThinking("gemini-2.5-flash"))
    }

    @Test fun plainReplyUntouched() {
        assertEquals("The sky is blue because of light scattering." to emptyList<Action>(), AiTags.extract("The sky is blue because of light scattering."))
    }
}

class ReminderTest {
    private fun at(h: Int, m: Int) = LocalDateTime.of(2026, 12, 15, h, m)

    @Test fun laterToday() = assertEquals(at(10, 30), Reminder.nextTrigger(at(10, 0), 10, 30))
    @Test fun sameMinuteMeansTomorrow() = assertEquals(at(10, 30).plusDays(1), Reminder.nextTrigger(at(10, 30), 10, 30))
    @Test fun earlierMeansTomorrow() = assertEquals(LocalDateTime.of(2026, 12, 16, 7, 0), Reminder.nextTrigger(at(23, 59), 7, 0))
    @Test fun doneClearsNextDay() {
        val r = Reminder(1, 8, 0, "water", doneOn = "2026-12-15")
        assertTrue(r.doneToday(java.time.LocalDate.of(2026, 12, 15)))
        assertFalse(r.doneToday(java.time.LocalDate.of(2026, 12, 16)))
    }
}

class ProgramCodecTest {
    @Test fun roundTrip() {
        val steps = listOf(Step(Block.FORWARD), Step(Block.SAY, "hi\tthere"), Step(Block.WAIT))
        val back = ProgramCodec.decode(ProgramCodec.encode(steps))
        assertEquals(listOf(Step(Block.FORWARD), Step(Block.SAY, "hi there"), Step(Block.WAIT)), back)
    }

    @Test fun badLinesIgnored() = assertEquals(listOf(Step(Block.SPIN)), ProgramCodec.decode("JUMP\n\nSPIN\n"))
}

class BeatOnsetTest {
    @Test fun loudFrameAfterQuietIsABeatOnce() {
        val o = BeatDetector.Onset()
        repeat(40) { assertFalse(o.feed(0.01f)) }
        assertTrue(o.feed(0.1f))
        assertFalse(o.feed(0.1f))   // too soon for another beat
    }

    @Test fun silenceIsNeverABeat() {
        val o = BeatDetector.Onset()
        repeat(100) { assertFalse(o.feed(0f)) }
    }
}

class LangTest {
    @Test fun speechTags() {
        assertEquals("en-US", Lang.EN.sttTag(Locale.US))
        assertEquals("en-IN", Lang.EN.sttTag(Locale.forLanguageTag("ta-IN")))
        assertEquals("ta-IN", Lang.TA.sttTag(Locale.US))
        assertEquals("es-ES", Lang.ES.sttTag(Locale.US))
        assertEquals("es-MX", Lang.ES.sttTag(Locale.forLanguageTag("es-MX")))
    }

    @Test fun defaultFromPhone() {
        assertEquals(Lang.HI, Lang.deviceDefault(Locale.forLanguageTag("hi-IN")))
        assertEquals(Lang.EN, Lang.deviceDefault(Locale.FRANCE))
    }
}
