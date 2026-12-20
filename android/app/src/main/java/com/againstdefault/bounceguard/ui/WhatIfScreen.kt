package com.againstdefault.bounceguard.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.againstdefault.bounceguard.engine.FreeToSpend
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.WhatIf
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.Chip
import com.againstdefault.bounceguard.ui.components.HeroCard
import com.againstdefault.bounceguard.ui.components.LinkCard
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.Status
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.i18n.tr
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins

/** What-if sliders (spec 6): salary late, surprise bill. [startDelayDays] / [startSurprise] (₹) pre-set from an Ask question. */
@Composable
fun WhatIfScreen(s: Snapshot, onBack: () -> Unit, onFix: () -> Unit, startDelayDays: Int = 0, startSurprise: Long = 0) {
    // 0–15 days and ₹0–20,000; a bigger value asked in Ask widens the slider (the bill rounds up to the next ₹500)
    val maxDays = startDelayDays.coerceIn(15, 30)
    val maxBill = maxOf(20_000L, (startSurprise.coerceAtLeast(0) + 499) / 500 * 500)
    var delay by rememberSaveable { mutableIntStateOf(startDelayDays.coerceIn(0, maxDays)) }
    var surprise by rememberSaveable { mutableLongStateOf((startSurprise.coerceAtLeast(0) + 499) / 500 * 500) }
    // the chart redraws only when a slider is let go (its draw-in animation restarts on every new line)
    var chartDelay by rememberSaveable { mutableIntStateOf(delay) }
    var chartSurprise by rememberSaveable { mutableLongStateOf(surprise) }

    val w = remember(s, delay, surprise) { WhatIf.run(s, delay, rupees(surprise)) }
    val chart = remember(s, chartDelay, chartSurprise) { WhatIf.run(s, chartDelay, rupees(chartSurprise)) }
    val first = w.shortfalls.firstOrNull()
    val hasSalary = w.freeNow.nextSalary != null

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("What if"), tr("Try a change"), onBack)

        BgCard(Modifier.rise(40), padding = 14.dp) {
            SliderRow("clock", Bg.Tint, tr("Salary comes {0} days late", delay), delay.toFloat(), 0f..maxDays.toFloat(), maxDays - 1, hasSalary,
                { delay = it.roundToInt() }, { chartDelay = delay })
            Spacer(Modifier.height(10.dp))
            SliderRow("receipt", Bg.Tint, tr("Surprise bill {0}", Fmt.rsWhole(rupees(surprise))), surprise.toFloat(), 0f..maxBill.toFloat(), (maxBill / 500).toInt() - 1, true,
                { surprise = (it / 500).roundToInt() * 500L }, { chartSurprise = surprise })
        }

        HeroCard(Modifier.rise(100)) {
            Text(tr("Free to spend till salary"), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(Fmt.rs(w.free.value), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 40.sp, letterSpacing = (-1).sp, color = colourOf(w.free))
                Text(tr("now {0}", Fmt.rs(w.freeNow.value)), Modifier.padding(bottom = 8.dp), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
            }
            w.free.nextSalary?.let {
                Text(tr("Salary on {0} · {1}/day", Fmt.wdm(it), Fmt.rsWhole(w.free.perDay)), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (first == null) {
                    Chip("Safe", Status.SAFE)
                    Text(tr("Everything still covered"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink, maxLines = 1)
                } else {
                    Chip("Short", Status.SHORT)
                    Text("${tr(first.bill.name)} · ${Fmt.dm(first.due)} · ${tr("{0} short", Fmt.rs(first.amount))}", fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.ShortInk, maxLines = 2)
                }
            }
        }

        val acct = chart.shortfalls.firstOrNull()?.account ?: s.salary?.account?.takeIf { it in chart.lines } ?: chart.lines.keys.firstOrNull()
        val line = acct?.let { chart.lines[it] }
        if (acct != null && line != null) {
            BgCard(Modifier.rise(220), padding = 14.dp) {
                Text(tr(acct.label), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Muted)
                Spacer(Modifier.height(6.dp))
                ForecastChart(line, chart.shortfalls.filter { it.account == acct }.map { it.due }, false)
                if (chart.shortfalls.none { it.account == acct }) {
                    Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(8.dp).background(Bg.Accent, CircleShape))
                        Text(tr("No shortfall in the next 35 days"), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink)
                    }
                }
            }
        }

        if (first != null) LinkCard("spark", tr("See the fix"), Fmt.wdm(first.due), onClick = onFix)
    }
}

private fun colourOf(f: FreeToSpend): Color = when (f.colour) {
    FreeToSpend.Colour.GREEN -> Bg.SafeInk
    FreeToSpend.Colour.AMBER -> Bg.WarnInk
    FreeToSpend.Colour.RED -> Bg.ShortInk
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun SliderRow(icon: String, tile: Color, label: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int, enabled: Boolean,
                      onChange: (Float) -> Unit, onDone: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CxTile(icon, tile, size = 36.dp)
        Text(label, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = if (enabled) Bg.Ink else Bg.Muted)
    }
    Slider(value = value, onValueChange = onChange, enabled = enabled, valueRange = range, steps = steps, onValueChangeFinished = onDone,
        colors = SliderDefaults.colors(thumbColor = Bg.Ink, activeTrackColor = Bg.Accent, inactiveTrackColor = Bg.Line, activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent),
        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        thumb = { com.againstdefault.bounceguard.ui.components.RoundThumb(enabled) })
}
