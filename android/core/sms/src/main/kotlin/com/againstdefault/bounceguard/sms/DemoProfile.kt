package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.AccountRef
import com.againstdefault.bounceguard.engine.Goal
import com.againstdefault.bounceguard.engine.Profile
import com.againstdefault.bounceguard.engine.rupees
import java.time.LocalDate

/** Ravi's onboarding answers for demo mode (the same story as the frames and the answer sheet). */
object DemoProfile {
    val SBI = AccountRef("SBI", "5678")
    val ICICI = AccountRef("ICICI", "1234")
    val profile = Profile(
        name = "Ravi", nameTe = "రవి", nameHi = "रवि", language = "te", age = 27, job = "salaried", dependants = 0, rent = rupees(12000),
        hasHealthCover = true, hasTermCover = false, investsMonthly = true,
        billLabels = mapOf("BAJAJ FIN" to "Bike EMI", "HDB FIN SERV EMI" to "Phone EMI", "ICCL-MF SIP" to "SIP", "Star Health" to "Health insurance"),
        mab = mapOf(SBI to rupees(3000)),
        // Ravi's Sunday answers for Goa (part of the made-up story): on track 4 of the last 5 weeks
        goals = listOf(Goal("Goa trip", rupees(40000), rupees(17500), LocalDate.of(2027, 6, 30), rupees(4500),
            saves = listOf(LocalDate.of(2027, 1, 3) to rupees(1500), LocalDate.of(2027, 1, 10) to rupees(1200),
                LocalDate.of(2027, 1, 24) to rupees(1100), LocalDate.of(2027, 1, 31) to rupees(1100)))),
        tone = "funny",
    )
}
