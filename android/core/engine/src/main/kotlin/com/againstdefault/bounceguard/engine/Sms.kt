package com.againstdefault.bounceguard.engine

import java.time.Instant

/** Where a transaction came from (spec data model: txn.source). */
enum class Source { SMS, NOTIFICATION, VOICE, MANUAL, DEMO }

/** One SMS as read from the inbox (or the demo inbox). The body is parsed and then thrown away. */
data class RawSms(val id: Long, val sender: String, val receivedAt: Instant, val body: String)
