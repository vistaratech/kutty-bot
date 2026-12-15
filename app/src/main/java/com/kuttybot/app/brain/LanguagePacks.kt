package com.kuttybot.app.brain

import com.kuttybot.app.i18n.Lang

/**
 * Voice command words for one language. Rules for a keyword:
 *  - "word" or "two words": matches whole words anywhere in the sentence; the last word may have a suffix
 *    (so "munnadi" also matches "munnadiye", but "aadu" does NOT match "paadu").
 *  - "=word": the whole sentence must be exactly this (for short words that also mean other things).
 * Accents are ignored ("atrás" = "atras").
 */
data class LanguagePack(
    val open: List<String>,
    val stop: List<String>,
    val forward: List<String>,
    val back: List<String>,
    val left: List<String>,
    val right: List<String>,
    val spin: List<String>,
    val dance: List<String>,
    val nod: List<String>,
    val wiggle: List<String>,
    val sleep: List<String>,
    val love: List<String>,
    val angry: List<String>,
    val timer: List<String>,
    val time: List<String>,
    val joke: List<String>
)

object LanguagePacks {
    val claude = listOf("claude", "cloude", "clawed", "க்ளாட்", "கிளாட்", "க்ளாடு", "क्लॉड", "क्लाउड")
    val gemini = listOf("gemini", "ஜெமினி", "जेमिनी")
    val chatgpt = listOf("chatgpt", "chat gpt", "சாட் ஜிபிடி", "சாட்ஜிபிடி", "चैटजीपीटी", "चैट जीपीटी")

    val EN = LanguagePack(
        open = listOf("open", "launch", "start"),
        stop = listOf("stop", "halt", "freeze", "=wait"),
        forward = listOf("forward", "go ahead", "move ahead", "come here", "=front", "=go"),
        back = listOf("backward", "go back", "move back", "reverse", "=back"),
        left = listOf("turn left", "go left", "move left", "=left"),
        right = listOf("turn right", "go right", "move right", "=right"),
        spin = listOf("spin", "turn around", "rotate"),
        dance = listOf("dance"),
        nod = listOf("nod", "say yes"),
        wiggle = listOf("wiggle", "shake"),
        sleep = listOf("sleep", "go to sleep", "good night", "sleepy"),
        love = listOf("love", "hug"),
        angry = listOf("angry", "mad", "grumpy"),
        timer = listOf("timer"),
        time = listOf("what time", "the time", "time is it", "time now"),
        joke = listOf("joke", "make me laugh", "something funny")
    )

    val TA = LanguagePack(
        open = listOf("open", "thira", "திற", "ஓபன்", "kooptu", "start"),
        stop = listOf("stop", "niruthu", "nillu", "நிறுத்து", "நில்லு", "ஸ்டாப்"),
        forward = listOf("munnadi", "munnaadi", "munnala", "forward", "front", "முன்னாடி", "முன்னால"),
        back = listOf("pinnadi", "pinnaadi", "pinnala", "backward", "back", "பின்னாடி", "பின்னால"),
        left = listOf("left", "idathu", "idadhu", "இடது", "லெஃப்ட்", "லெப்ட்"),
        right = listOf("right", "valathu", "valadhu", "வலது", "ரைட்"),
        spin = listOf("spin", "suthu", "suttru", "suthi", "சுத்து", "சுற்று"),
        dance = listOf("dance", "aadu", "ஆடு", "டான்ஸ்"),
        nod = listOf("nod", "thalai aattu", "thala aattu", "தலை"),
        wiggle = listOf("wiggle", "nelivu", "nelinju", "நெளி"),
        sleep = listOf("thoongu", "sleep", "தூங்கு"),
        love = listOf("love", "anbu", "அன்பு", "லவ்"),
        angry = listOf("kobam", "kovam", "angry", "கோபம்"),
        timer = listOf("timer", "டைமர்"),
        time = listOf("time enna", "mani enna", "time ennachu", "what time", "நேரம்", "மணி என்ன", "டைம் என்ன"),
        joke = listOf("joke", "ஜோக்", "sirikka vai", "sirikka vaii")
    )

    val HI = LanguagePack(
        open = listOf("खोलो", "खोल", "ओपन", "kholo", "khol", "open", "चालू", "chalu"),
        stop = listOf("रुको", "रुक जाओ", "ruko", "ruk jao", "stop", "स्टॉप", "ठहरो", "बस करो", "=बस"),
        forward = listOf("आगे", "aage", "aagey", "forward"),
        back = listOf("पीछे", "peeche", "piche", "backward", "=back"),
        left = listOf("बाएं", "बाएँ", "बायें", "baayen", "bayen", "लेफ्ट", "left"),
        right = listOf("दाएं", "दाएँ", "दायें", "daayen", "dayen", "राइट", "right"),
        spin = listOf("घूमो", "घूम", "ghoomo", "ghumo", "spin"),
        dance = listOf("नाचो", "नाच", "डांस", "nacho", "naach", "dance"),
        nod = listOf("सिर हिलाओ", "sar hilao", "sir hilao", "nod"),
        wiggle = listOf("मटको", "हिलो", "matko", "hilo", "wiggle"),
        sleep = listOf("सो जाओ", "=सो", "सोने", "नींद", "so jao", "sleep"),
        love = listOf("प्यार", "लव", "pyaar", "pyar", "love"),
        angry = listOf("गुस्सा", "ग़ुस्सा", "gussa", "angry"),
        timer = listOf("टाइमर", "timer"),
        time = listOf("कितने बजे", "क्या टाइम", "टाइम क्या", "समय क्या", "kitne baje", "time kya", "kya time", "what time"),
        joke = listOf("चुटकुला", "जोक", "हंसाओ", "chutkula", "joke")
    )

    val ES = LanguagePack(
        open = listOf("abre", "abrir", "abra", "open"),
        stop = listOf("detente", "alto", "parar", "para ya", "quieto", "frena", "stop", "=para"),
        forward = listOf("adelante", "avanza", "avanzar", "hacia delante", "ven aqui", "forward"),
        back = listOf("atrás", "retrocede", "retroceder", "hacia atrás", "backward"),
        left = listOf("izquierda", "left"),
        right = listOf("derecha", "right"),
        spin = listOf("gira", "girar", "da una vuelta", "date la vuelta", "spin"),
        dance = listOf("baila", "bailar", "baile", "dance"),
        nod = listOf("asiente", "di que sí", "nod"),
        wiggle = listOf("menéate", "menea", "wiggle"),
        sleep = listOf("duerme", "dormir", "a dormir", "buenas noches", "sleep"),
        love = listOf("amor", "te quiero", "abrazo", "love"),
        angry = listOf("enojado", "enfadado", "enfádate", "angry"),
        timer = listOf("temporizador", "cronómetro", "timer"),
        time = listOf("qué hora", "la hora", "what time"),
        joke = listOf("chiste", "hazme reír", "algo gracioso", "joke")
    )

    fun of(lang: Lang): LanguagePack = when (lang) {
        Lang.EN -> EN; Lang.TA -> TA; Lang.HI -> HI; Lang.ES -> ES
    }
}
