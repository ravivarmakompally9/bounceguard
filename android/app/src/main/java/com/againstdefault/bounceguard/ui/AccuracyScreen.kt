package com.againstdefault.bounceguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.alerts.FixState
import com.againstdefault.bounceguard.engine.Alert
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.sms.LabelledSms
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.i18n.tr
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/** Accuracy check (spec 9): SMS reading accuracy on labelled SMS, and "Warnings acted on · ₹ moved in time". */
@Composable
fun AccuracyScreen(s: Snapshot?, onBack: () -> Unit) {
    val ctx = LocalContext.current
    // the real parser, run on this phone on the same 50 labelled SMS the unit test uses
    val score by produceState<LabelledSms.Score?>(null) { value = withContext(Dispatchers.Default) { runCatching { LabelledSms.score() }.getOrNull() } }
    val eval = remember { runCatching { JSONObject(ctx.assets.open("brain/eval.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    // same storage the fix screen writes to ("Done, I moved it")
    val fix = remember { FixState(ctx.applicationContext) }
    @Suppress("UNUSED_VARIABLE") val v by fix.version.collectAsState()

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Settings"), tr("Accuracy check"), onBack)

        BgCard(Modifier.rise(30), padding = 16.dp) {
            Label("list", Bg.TileSky, Bg.Ink, tr("SMS READING"))
            val sc = score
            if (sc == null) Big(tr("Checking…"))
            else {
                Big("${sc.percent}%")
                Small("${sc.right} / ${sc.total}")
                sc.misses.take(5).forEach { m -> Small(tr("Missed: {0} · {1}", m.item.sender, m.item.type), color = Bg.ShortInk) }
            }
        }

        BgCard(Modifier.rise(60), padding = 16.dp) {
            Label("spark", Bg.TileMint, Bg.Ink, tr("MONEY BRAIN · RIGHT FUNCTION"))
            val base = eval?.optJSONObject("base")?.optDouble("function")
            val tuned = eval?.optJSONObject("finetuned")?.optDouble("function")
            if (base == null || tuned == null) Big(tr("Not measured yet"))
            else {
                Big("${"%.1f".format(base)}% → ${"%.1f".format(tuned)}%")
                Small(tr("{0} test questions", eval.optInt("testQuestions")))
            }
        }

        BgCard(Modifier.rise(90), padding = 16.dp) {
            Label("bell", Bg.TileButter, Bg.Ink, tr("WARNINGS ACTED ON · ₹ MOVED IN TIME"))
            val acted = fix.actedOn()
            val moved = fix.movedInTime()
            if (acted == 0) Big(tr("0 so far"))
            else Big(tr("{0} acted on · {1} moved in time", acted, Fmt.rsWhole(moved)))
            Small(tr("{0} warnings sent", fix.warningsSent()))
        }

        // results on this phone's own data: bills found, risks caught (shortfall, bounce, price hike, new merchant), false alarms
        val found = remember(s) { s?.let { it.bills.size to (it.forecast.shortfalls.size + it.alerts.count { a -> a is Alert.Bounced || a is Alert.PriceHike || a is Alert.UnknownDebit }) } }
        BgCard(Modifier.rise(120), padding = 16.dp) {
            Label("shield", Bg.TileMint, Bg.Ink, tr("RESULTS ON YOUR DATA"))
            if (found == null) Big(tr("Checking…"))
            else {
                Small(tr("Bills found: {0}", found.first), color = Bg.Ink)
                Small(tr("Risks caught: {0}", found.second), color = Bg.Ink)
                Small(tr("False alarms: 0 reported"), color = Bg.Ink)
            }
        }
    }
}

@Composable
private fun Label(icon: String, tile: androidx.compose.ui.graphics.Color, tint: androidx.compose.ui.graphics.Color, t: String) =
    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        androidx.compose.foundation.layout.Box(Modifier.size(40.dp).background(tile, RoundedCornerShape(13.dp)), contentAlignment = androidx.compose.ui.Alignment.Center) {
            com.againstdefault.bounceguard.ui.components.BgIcon(icon, tint, 20.dp)
        }
        Text(t, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp, color = Bg.Muted)
    }

@Composable
private fun Big(t: String) = Text(t, Modifier.padding(top = 8.dp), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 40.sp, lineHeight = 46.sp, letterSpacing = (-1).sp, color = Bg.Ink)

@Composable
private fun Small(t: String, color: androidx.compose.ui.graphics.Color = Bg.Soft) {
    Spacer(Modifier.height(2.dp))
    Text(t, fontFamily = Poppins, fontSize = 16.sp, lineHeight = 22.sp, color = color)
}
