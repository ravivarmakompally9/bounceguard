package com.againstdefault.bounceguard.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec 2.1: clean merchant names, e.g. "BILLDESK*SPTFY" -> Spotify. */
class MerchantsTest {
    private fun name(raw: String) = Merchants.displayName(Merchants.key(raw))

    @Test fun billdeskSpotify() = assertEquals("Spotify", name("BILLDESK*SPTFY"))
    @Test fun aggregatorPrefixesAreStripped() {
        assertEquals("Netflix", name("RAZORPAY*NFLX"))
        assertEquals("Swiggy", name("PAYU*SWIGGY"))
        assertEquals("Amazon", name("POS AMZN MKTP"))
        assertEquals("Zomato", name("UPI/ZOMATO/123456"))
        assertEquals("Jio", name("PAYTM*JIO PREPAID"))
        assertEquals("BESCOM electricity", name("BILLDESK*BESCOM"))
        assertEquals("ACT Fibernet", name("CCAVENUE*ACT FIBERNET"))
        assertEquals("Airtel", name("NACH-AIRTEL"))
    }
    @Test fun shortCodesMatchWholeWordsOnly() {
        assertEquals("Motorola Store", name("MOTOROLA STORE"))
        assertEquals("Jiomart", name("JIOMART"))
    }
    @Test fun knownNamesAndBareAggregatorStay() {
        assertEquals("PlayMax (via CCAvenue)", name("CCAVENUE*PLAYMAX"))
        assertEquals("Bajaj Finance", name("ACH D- BAJAJ FIN"))
        assertEquals("Paytm", name("PAYTM"))
    }
}
