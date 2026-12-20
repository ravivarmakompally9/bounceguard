package com.againstdefault.bounceguard.ask

import com.againstdefault.bounceguard.ui.i18n.I18n
import com.againstdefault.bounceguard.ui.i18n.tr

/**
 * The Ask screen's own texts in the app language (kept here so the shared table generator never overwrites them).
 * Falls back to the shared [tr] table, then English. Needs a native speaker's check.
 */
internal fun at(en: String, vararg args: Any?): String {
    val local = when (I18n.lang) { "te" -> ASK_TE[en]; "hi" -> ASK_HI[en]; else -> null } ?: return tr(en, *args)
    var s = local; args.forEachIndexed { i, a -> s = s.replace("{$i}", a.toString()) }; return s
}

/** Example questions in the app language only (no mixed-language chips). */
internal fun askExamples(): List<String> = when (I18n.lang) {
    "te" -> listOf("ఈరోజు ₹2,000 ఖర్చు చేయొచ్చా?", "బైక్ EMI కి బ్యాలెన్స్ సరిపోతుందా?", "₹15,000 ఫోన్ కొనొచ్చా?", "గోవా ట్రిప్ కి ఎంత సేవ్ చేశాను?", "నాకు మోటివేషన్ ఇవ్వు", "జీతం లేట్ అయితే?", "నా మనీ హెల్త్ ఎలా ఉంది?")
    "hi" -> listOf("आज ₹2,000 खर्च कर सकता हूँ?", "बाइक EMI के लिए बैलेंस है?", "₹15,000 का फ़ोन ले लूँ?", "गोवा के लिए कितना बचाया?", "मुझे मोटिवेट करो", "सैलरी लेट आए तो?", "मेरी मनी हेल्थ कैसी है?")
    else -> listOf("Can I spend ₹2,000 today?", "Is my bike EMI covered?", "Can I buy a ₹15,000 phone?", "How much have I saved for Goa?", "Motivate me", "What if my salary is late?", "How is my money health?")
}

private val ASK_TE = mapOf(
    "Ask anything" to "ఏదైనా అడగండి",
    "Tap and speak: Telugu, Hindi or English, mixed is fine" to "నొక్కి మాట్లాడండి: తెలుగు, హిందీ లేదా ఇంగ్లీష్, కలిపినా పర్వాలేదు",
    "Listening… tap when you're done" to "వింటున్నాను… అయ్యాక నొక్కండి",
    "Speaking…" to "చెబుతున్నాను…", "Thinking…" to "ఆలోచిస్తున్నాను…", "Thinking on this phone…" to "ఈ ఫోన్‌లోనే ఆలోచిస్తున్నాను…",
    "Heard in {0}" to "{0}లో విన్నాను",
    "Voice on" to "వాయిస్ ఆన్", "Voice off" to "వాయిస్ ఆఫ్", "Stop" to "ఆపండి", "Hear it" to "వినండి",
    "Didn't catch that. Tap the mic and speak." to "సరిగా వినపడలేదు. మైక్ నొక్కి మళ్ళీ చెప్పండి.",
    "The microphone is needed to hear your question. You can still type." to "మీ ప్రశ్న వినడానికి మైక్ అనుమతి కావాలి. టైప్ కూడా చేయొచ్చు.",
    "Turn on demo mode first." to "ముందు డెమో మోడ్ ఆన్ చేయండి.",
    "Or type your question" to "లేదా మీ ప్రశ్న టైప్ చేయండి", "Ask" to "అడుగు",
    "Money Brain ready" to "మనీ బ్రెయిన్ సిద్ధం", "Loading the Money Brain…" to "మనీ బ్రెయిన్ లోడ్ అవుతోంది…",
    "Money Brain not available: keyword rules answer instead" to "మనీ బ్రెయిన్ అందుబాటులో లేదు: కీవర్డ్ నియమాలు సమాధానం ఇస్తాయి",
    "on this phone, offline" to "ఈ ఫోన్‌లోనే, ఆఫ్‌లైన్",
    "Money Brain" to "మనీ బ్రెయిన్", "Keyword rules" to "కీవర్డ్ నియమాలు", "The reminder rings in 10 seconds." to "రిమైండర్ 10 సెకన్లలో మోగుతుంది.",
    "Tap and speak" to "నొక్కి మాట్లాడండి", "Listening…" to "వింటున్నాను…", "Type a question" to "ప్రశ్న టైప్ చేయండి",
    "Heard: “{0}”" to "విన్నది: “{0}”", "Spent ₹" to "ఖర్చు పెట్టాను ₹",
)
private val ASK_HI = mapOf(
    "Ask anything" to "कुछ भी पूछिए",
    "Tap and speak: Telugu, Hindi or English, mixed is fine" to "दबाइए और बोलिए: तेलुगु, हिंदी या अंग्रेज़ी, मिलाकर भी चलेगा",
    "Listening… tap when you're done" to "सुन रहा हूँ… पूरा होने पर दबाइए",
    "Speaking…" to "बोल रहा हूँ…", "Thinking…" to "सोच रहा हूँ…", "Thinking on this phone…" to "इसी फ़ोन पर सोच रहा हूँ…",
    "Heard in {0}" to "{0} में सुना",
    "Voice on" to "आवाज़ चालू", "Voice off" to "आवाज़ बंद", "Stop" to "रोकें", "Hear it" to "सुनिए",
    "Didn't catch that. Tap the mic and speak." to "ठीक से सुनाई नहीं दिया। माइक दबाकर फिर बोलिए।",
    "The microphone is needed to hear your question. You can still type." to "सवाल सुनने के लिए माइक की अनुमति चाहिए। आप टाइप भी कर सकते हैं।",
    "Turn on demo mode first." to "पहले डेमो मोड चालू कीजिए।",
    "Or type your question" to "या अपना सवाल टाइप कीजिए", "Ask" to "पूछें",
    "Money Brain ready" to "मनी ब्रेन तैयार", "Loading the Money Brain…" to "मनी ब्रेन लोड हो रहा है…",
    "Money Brain not available: keyword rules answer instead" to "मनी ब्रेन उपलब्ध नहीं: कीवर्ड नियम जवाब देंगे",
    "on this phone, offline" to "इसी फ़ोन पर, ऑफ़लाइन",
    "Money Brain" to "मनी ब्रेन", "Keyword rules" to "कीवर्ड नियम", "The reminder rings in 10 seconds." to "रिमाइंडर 10 सेकंड में बजेगा।",
    "Tap and speak" to "दबाइए और बोलिए", "Listening…" to "सुन रहा हूँ…", "Type a question" to "सवाल टाइप कीजिए",
    "Heard: “{0}”" to "सुना: “{0}”", "Spent ₹" to "खर्च किए ₹",
)
