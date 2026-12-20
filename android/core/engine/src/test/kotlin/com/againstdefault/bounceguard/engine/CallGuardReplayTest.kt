package com.againstdefault.bounceguard.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Replays the Money Brain's real outputs (model/train/results/<label>.json, made by eval_litert.py on the laptop)
 * through CallGuard and reports right-action counts before → after, per set and per action.
 * REPLAY=label1,label2 picks the sets (default: the spoken design sets). The clean test set must never lose a question.
 */
class CallGuardReplayTest {
    private val dir = File("../../../model/train/results")

    private fun replay(label: String): Triple<Int, Int, Int> {
        val f = File(dir, "$label.json"); if (!f.exists()) { println("skip $label (no file)"); return Triple(0, 0, 0) }
        val preds = Json.parseToJsonElement(f.readText()).jsonObject["predictions"]!!.jsonArray
        var before = 0; var after = 0; val fixed = mutableMapOf<String, Int>(); val broken = mutableListOf<String>()
        for (p in preds) {
            val o = p.jsonObject
            val want = o["call"]!!.jsonObject["name"]!!.jsonPrimitive.content
            val q = o["query"]!!.jsonPrimitive.content
            val raw = o["raw"]?.jsonPrimitive?.content ?: ""
            val call = BrainCall.parse(raw) ?: continue.also { /* unreadable output: counted as wrong in both */ }
            val hasAmount = RuleRouter.amount(NumberWords.toDigits(q)) != null
            val g = CallGuard.check(call, q, hasAmount)
            if (call.name == want) before++
            if (g.name == want) after++
            if (call.name != want && g.name == want) fixed[want] = (fixed[want] ?: 0) + 1
            if (call.name == want && g.name != want) broken += "$want→${g.name}: $q"
        }
        println("== $label: right action ${before}/${preds.size} → ${after}/${preds.size}; fixed $fixed; broke ${broken.size}")
        broken.take(30).forEach { println("   BROKE $it") }
        return Triple(before, after, broken.size)
    }

    @Test fun replayDesignSets() {
        val labels = (System.getenv("REPLAY") ?: "r3-design-val3,r3-design-train3").split(",").map { it.trim() }.filter { it.isNotEmpty() }
        val results = labels.associateWith { replay(it) }
        // the gate: the clean typed test set never loses a question
        results["litert-r3"]?.let { (b, a, broke) -> assertTrue("clean set lost questions ($b → $a, broke $broke)", broke == 0 && a >= b) }
    }
}
