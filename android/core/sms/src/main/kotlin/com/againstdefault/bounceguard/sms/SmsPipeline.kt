package com.againstdefault.bounceguard.sms

import com.againstdefault.bounceguard.engine.MoneyEvent
import com.againstdefault.bounceguard.engine.RawSms

/** Sender filter → duplicate guard → regex parser. What the regex can't read goes to [notUnderstood]. */
object SmsPipeline {
    data class Output(
        val events: List<MoneyEvent>,
        val notUnderstood: List<RawSms>,
        val ignored: Int,
        val duplicates: Int,
        /** hash of every SMS seen, for the sms_seen table. */
        val hashes: Map<Long, String>,
    ) {
        val bankSms: Int get() = events.size + notUnderstood.size
        val regexRate: Double get() = if (bankSms == 0) 1.0 else events.size.toDouble() / bankSms
    }

    fun run(inbox: List<RawSms>, alreadySeen: Set<String> = emptySet()): Output {
        val seen = alreadySeen.toMutableSet()
        val events = mutableListOf<MoneyEvent>()
        val unknown = mutableListOf<RawSms>()
        val hashes = LinkedHashMap<Long, String>()
        var ignored = 0; var dups = 0
        for (sms in inbox.sortedBy { it.receivedAt }) {
            val h = sms.smsHash()
            if (!seen.add(h)) { dups++; continue }
            hashes[sms.id] = h
            when (val r = SmsParser.parse(sms)) {
                is SmsParser.Result.Parsed -> events += r.event
                is SmsParser.Result.Ignored -> ignored++
                is SmsParser.Result.NotUnderstood -> unknown += sms
            }
        }
        return Output(events, unknown, ignored, dups, hashes)
    }
}
