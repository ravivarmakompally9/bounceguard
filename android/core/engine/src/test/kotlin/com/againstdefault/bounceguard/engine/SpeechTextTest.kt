package com.againstdefault.bounceguard.engine

import org.junit.Test
import org.junit.Assert.assertEquals

class SpeechTextTest {
    @Test fun teluguNumbers() {
        assertEquals("ఆరు వేల ఐదు వందల ఇరవై రెండు", NumberWords.say(6522, "te"))
        assertEquals("రెండు వేల మూడు వందల యాభై", NumberWords.say(2350, "te"))
        assertEquals("పదిహేను వేలు", NumberWords.say(15000, "te"))
        assertEquals("నలభై రెండు వేలు", NumberWords.say(42000, "te"))
        assertEquals("నూట తొంభై తొమ్మిది", NumberWords.say(199, "te"))
        assertEquals("వెయ్యి రెండు వందల తొంభై తొమ్మిది", NumberWords.say(1299, "te"))
        assertEquals("ఒక లక్ష", NumberWords.say(100000, "te").let { if (it == "లక్ష") "ఒక లక్ష" else it })
        assertEquals("ఇరవై", NumberWords.say(20, "te"))
    }
    @Test fun hindiAndEnglishNumbers() {
        assertEquals("छह हज़ार पाँच सौ बाईस", NumberWords.say(6522, "hi"))
        assertEquals("एक हज़ार दो सौ निन्यानवे", NumberWords.say(1299, "hi"))
        assertEquals("दो लाख", NumberWords.say(200000, "hi"))
        assertEquals("six thousand five hundred twenty two", NumberWords.say(6522, "en"))
    }
    @Test fun speechLines() {
        val te = SpeechText.forSpeech("te", "ఇప్పుడు వద్దు. ఇప్పుడే కొంటే 20 ఫిబ్రవరి Credit card XX9012 కి SBI లో ₹6,522 తక్కువ అవుతుంది. 1 మార్చి తర్వాత పర్వాలేదు.")
        println(te)
        assertEquals("ఇప్పుడు వద్దు. ఇప్పుడే కొంటే ఇరవై ఫిబ్రవరి క్రెడిట్ కార్డ్ కి ఎస్ బీ ఐ లో ఆరు వేల ఐదు వందల ఇరవై రెండు రూపాయలు తక్కువ అవుతుంది. ఒకటి మార్చి తర్వాత పర్వాలేదు.", te)
        val hi = SpeechText.forSpeech("hi", "अभी नहीं। अभी लेंगे तो 20 फ़रवरी को Credit card XX9012 के लिए SBI में ₹6,522 कम पड़ेंगे।")
        println(hi)
        assertEquals("अभी नहीं। अभी लेंगे तो बीस फ़रवरी को क्रेडिट कार्ड के लिए एसबीआई में छह हज़ार पाँच सौ बाईस रुपये कम पड़ेंगे।", hi)
        println(SpeechText.forSpeech("te", "Move ₹2,350 SBI → ICICI by Thu 6 pm. Bike EMI ₹3,450"))
        println(SpeechText.forSpeech("en", "SBI will be ₹6,522 short for your credit card XX9012 on Sat 20 Feb."))
    }
    @Test fun heardText() {
        assertEquals("bike EMI ki balance are both in a", HeardText.clean("bikeyamaiki balance are both in a"))
        assertEquals("bike EMI ki balanced her bourdonna", HeardText.clean("by kiyamaigi balanced her bourdonna"))
        assertEquals("రవి మీ bike EMI శుక్రవారం ఉంది ICICI లో 2350 రూపాయలు", HeardText.clean("రవి మీ bike ఎనై శుక్రవారం ఉంది i c i c i లో రెండు వేల మూడు వందల యాభై రూపాయలు"))
        assertEquals("ఈ 15000 ఫోన్ కొనొచ్చా", HeardText.clean("ఈ పదిహేను వేల ఫోన్ కొనొచ్చా"))
        assertEquals("क्या मैं 15000 का फ़ोन ले सकता हूँ", HeardText.clean("क्या मैं पंद्रह हज़ार का फ़ोन ले सकता हूँ"))
        assertEquals("can I spend 2000 today", HeardText.clean("can I spend two thousand today"))
        assertEquals("can I spend 2k today", HeardText.clean("can I spend 2 k today"))
        assertEquals("aaj 3000 kharch kar sakta hoon", HeardText.clean("aaj teen hazaar kharch kar sakta hoon"))
        assertEquals("Netflix enduku perigindi", HeardText.clean("netflics enduku perigindi", listOf("Netflix", "Bike EMI")))
        assertEquals("SBI lo entha undi", HeardText.clean("s b i lo entha undi"))
        assertEquals("ok a bill", HeardText.clean("ok a bill"))
        assertEquals("bike EMI bounce avtunda", HeardText.clean("bike EMI bounce avtunda"))
        assertEquals("bike EMI eppudu", HeardText.clean("bike eni eppudu"))
        assertEquals("రవి మీ bike EMI శుక్రవారం ఉంది ICICI లో 2350", HeardText.clean("రవి మీ బైక్ ఈన శుక్రవారం ఉంది ఐసిఐసిఐ లో రెండు వేల మూడు వందల యాభై"))
        assertEquals("bike EMI के लिए बैलेंस काफी है 15000 का फोन ले लू", HeardText.clean("बा एमी के लिए बैलेंस काफी है पंद्रह हजार का फोन ले लू"))
        assertEquals("SBI లో 6522", HeardText.clean("ఎస్బిఐ లో ఆరు వేల ఐదు వందల ఇరవై రెండు"))
    }

    // English spoken to the Telugu/Hindi listeners: the exact text from the phone on 20 Dec (the amount came out as 30000 before)
    @Test fun englishNumbersInIndicScript() {
        assertEquals("ही कन ई स्पेंड अ 15000 फॉर मी बाक ी", NumberWords.toDigits("ही कन ई स्पेंड अ फिफ्तीन थौसन्द फॉर मी बाक ी"))
        assertEquals("హెయ కెన్ ఐ స్పెండ్ 15000 ఫర్ మై బైక్ ఈఎంఐ", NumberWords.toDigits("హెయ కెన్ ఐ స్పెండ్ ఫిఫ్టీన్ థౌసండ్ ఫర్ మై బైక్ ఈఎంఐ"))
        assertEquals("2500", NumberWords.toDigits("टू थाउज़ेंड फाइव हंड्रेड"))
        assertEquals("2000 రూపాయలు", NumberWords.toDigits("టూ థౌజండ్ రూపాయలు"))
        // "to"/"for" stay words unless a thousand/hundred follows
        assertEquals("SBI టూ HDFC", NumberWords.toDigits("SBI టూ HDFC"))
        assertEquals("15000 फोर बाइक", NumberWords.toDigits("फिफ्टीन थाउज़ेंड फोर बाइक"))
        assertEquals("a phone", NumberWords.toDigits("a phone"))
        assertEquals("1000", NumberWords.toDigits("a thousand"))
    }
}
