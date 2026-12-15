package com.kuttybot.app

import com.kuttybot.app.brain.Action
import com.kuttybot.app.brain.AiApp
import com.kuttybot.app.brain.CommandParser
import com.kuttybot.app.brain.Moves
import com.kuttybot.app.i18n.Lang
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommandParserTest {
    private fun p(text: String, lang: Lang) = CommandParser.parse(text, lang)

    @Test fun tanglishMoves() {
        assertEquals(Moves.FORWARD, p("munnadi po", Lang.TA))
        assertEquals(Moves.BACK, p("pinnadi po", Lang.TA))
        assertEquals(Action.Trick("dance"), p("dance aadu", Lang.TA))
        assertEquals(Action.Stop, p("niruthu", Lang.TA))
    }

    @Test fun tamilScript() {
        assertEquals(Moves.FORWARD, p("முன்னாடி போ", Lang.TA))
        assertEquals(Action.Mood("sleepy"), p("தூங்கு", Lang.TA))
    }

    /** v1 bug: "aadu" matched inside "paadu" (sing), so asking for a song made the robot dance. */
    @Test fun wholeWordsOnly() {
        assertTrue(p("oru paattu paadu", Lang.TA) is Action.Chat)
        assertTrue(p("thanks for the feedback", Lang.EN) is Action.Chat)
        assertTrue(p("that's right", Lang.EN) is Action.Chat)
        assertEquals(Moves.RIGHT, p("right", Lang.EN))
        assertEquals(Moves.LEFT, p("turn left please", Lang.EN))
    }

    @Test fun timerReadsTheNumber() {
        assertEquals(Action.Timer(10), p("10 minute timer", Lang.TA))
        assertEquals(Action.Timer(5), p("set a timer for 5 minutes", Lang.EN))
        assertEquals(Action.Timer(25), p("timer", Lang.EN))
        assertEquals(Action.Timer(180), p("timer 999", Lang.EN))
        assertEquals(Action.Timer(10), p("१० मिनट टाइमर", Lang.HI))
    }

    @Test fun openApps() {
        assertEquals(Action.OpenApp(AiApp.CLAUDE), p("Claude open pannu", Lang.TA))
        assertEquals(Action.OpenApp(AiApp.GEMINI), p("open Gemini", Lang.EN))
        assertEquals(Action.OpenApp(AiApp.CHATGPT), p("abre chat gpt", Lang.ES))
        // naming an app without asking to open it is just a question
        assertTrue(p("what is claude", Lang.EN) is Action.Chat)
    }

    @Test fun hindi() {
        assertEquals(Moves.FORWARD, p("आगे चलो", Lang.HI))
        assertEquals(Action.Stop, p("रुको", Lang.HI))
        assertEquals(Action.Trick("dance"), p("नाचो", Lang.HI))
        assertEquals(Action.Time, p("कितने बजे हैं", Lang.HI))
        // "सो" (sleep) must not fire inside "सोचो" (think)
        assertTrue(p("सोचो", Lang.HI) is Action.Chat)
    }

    @Test fun spanish() {
        assertEquals(Action.Trick("dance"), p("baila por favor", Lang.ES))
        assertEquals(Moves.BACK, p("ve hacia atrás", Lang.ES))
        assertEquals(Action.Time, p("¿Qué hora es?", Lang.ES))
        assertEquals(Action.Stop, p("¡Para!", Lang.ES))
        // "para" also means "for": only a bare "para" is a stop
        assertTrue(p("una canción para mí", Lang.ES) is Action.Chat)
    }

    @Test fun englishAlwaysWorks() {
        assertEquals(Action.Stop, p("stop", Lang.HI))
        assertEquals(Action.Joke, p("tell me a joke", Lang.ES))
        assertEquals(Action.Time, p("what time is it", Lang.EN))
    }

    @Test fun emptyAndOther() {
        assertTrue(p("   ", Lang.EN) is Action.Chat)
        assertEquals(Action.Chat("why is the sky blue"), p("why is the sky blue", Lang.EN))
    }
}
