package com.againstdefault.bounceguard.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.engine.Envelope
import com.againstdefault.bounceguard.engine.Envelopes
import com.againstdefault.bounceguard.engine.Merchants
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.IconTile
import com.againstdefault.bounceguard.ui.components.Illustration
import com.againstdefault.bounceguard.ui.components.LocalAskAbout
import com.againstdefault.bounceguard.ui.components.Pill
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.askAbout
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.i18n.tr
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins
import kotlin.math.PI
import kotlin.math.sin

/**
 * Spending envelopes ("Stash" style): one soft card per everyday category with what is left of the usual month
 * and an orange wave showing how much is used. Every number comes from [Envelopes] (engine); the screen only draws.
 */
@Composable
fun EnvelopesScreen(s: Snapshot, onBack: () -> Unit) {
    val r = remember(s) { Envelopes.of(s) }
    val ask = LocalAskAbout.current
    val openTx = com.againstdefault.bounceguard.ui.components.LocalOpen.current   // tap: the payments behind it; long-press still asks
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("", tr("Envelopes"), onBack)
        if (r.envelopes.isEmpty()) {
            Spacer(Modifier.height(24.dp))
            Illustration(R.drawable.ill_budgeting, 200.dp)
            Text(tr("No spending yet"), Modifier.fillMaxWidth(), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 20.sp,
                color = Bg.Ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            return@Column
        }

        // hero: everyday spending this month vs the usual month, and today's free-to-spend per day
        val f = s.forecast.freeToSpend
        val usual = r.everydayUsual
        BgCard(Modifier.rise(), padding = 18.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(tr("Everyday spending"), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 14.sp, color = Bg.Muted, maxLines = 1)
                IconTile("wallet", tile = Bg.Tint, ink = Bg.Accent, size = 34.dp)
            }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(Fmt.rsWhole(r.everydaySpent), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 32.sp, letterSpacing = (-0.6).sp, color = Bg.Ink, maxLines = 1)
                if (usual != null) Text(tr("of {0}", Fmt.rsWhole(usual)), Modifier.padding(bottom = 7.dp), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted, maxLines = 1)
            }
            if (usual != null) {
                Spacer(Modifier.height(12.dp))
                val frac = if (usual > 0) (r.everydaySpent.toFloat() / usual).coerceIn(0f, 1f) else 1f
                Box(Modifier.fillMaxWidth().height(8.dp).background(Bg.Line, RoundedCornerShape(50))) {
                    Box(Modifier.fillMaxWidth(frac).fillMaxHeight().background(if (r.everydaySpent > usual) Bg.AmberC else Bg.Accent, RoundedCornerShape(50)))
                }
            }
            Spacer(Modifier.height(14.dp))
            Pill(if (f.value > 0) tr("{0}/day left", Fmt.rsWhole(f.perDay)) else tr("Nothing free until salary"), dot = if (f.value > 0) Bg.MoneyGreen else Bg.AmberC)
        }

        // the envelopes, two per row (no lazy grid: the shell already scrolls)
        r.envelopes.chunked(2).forEachIndexed { row, pair ->
            Row(Modifier.fillMaxWidth().rise(40 + row * 30), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                pair.forEach { e ->
                    val q = tr("How much did I spend on {0}?", tr(e.label))
                    EnvelopeCard(e, Modifier.weight(1f).askAbout(q) { openTx("transactions") })
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private fun iconFor(c: Merchants.Category) = when (c) {
    Merchants.Category.FOOD -> "gift"
    Merchants.Category.GROCERY -> "list"
    Merchants.Category.TRAVEL -> "send"
    Merchants.Category.FUEL -> "bolt"
    Merchants.Category.SHOPPING -> "card"
    Merchants.Category.VEHICLE -> "settings"
    Merchants.Category.CASH -> "cash"
    Merchants.Category.OTHER -> "wallet"
}

@Composable
private fun EnvelopeCard(e: Envelope, modifier: Modifier) {
    val shape = RoundedCornerShape(Bg.CardRadius)
    val hasBudget = (e.usual ?: 0) > 0   // no spending in earlier months: show plain spent, no wave
    val target = if (!hasBudget) 0f else (e.percentUsed / 100f).coerceIn(0f, 1f)
    val level = remember(e) { Animatable(0f) }
    LaunchedEffect(e) { level.animateTo(target, tween(900, easing = FastOutSlowInEasing)) }
    val waveC = if (e.over) Bg.AmberC else Bg.Accent
    Box(
        modifier.height(176.dp)
            .shadow(8.dp, shape, ambientColor = Bg.Ink.copy(alpha = 0.06f), spotColor = Bg.Ink.copy(alpha = 0.06f))
            .clip(shape).background(Bg.White).border(1.dp, Bg.CardBorder, shape)
            .drawBehind {
                val fl = level.value
                if (fl <= 0f) return@drawBehind
                val amp = 5.dp.toPx()
                val top = size.height * (1f - fl) + if (fl >= 1f) 0f else amp
                val wave = Path().apply {
                    moveTo(0f, size.height)
                    lineTo(0f, top)
                    val steps = 32
                    for (i in 0..steps) {
                        val x = size.width * i / steps
                        lineTo(x, top + amp * sin(2 * PI * i / steps * 1.5).toFloat())
                    }
                    lineTo(size.width, size.height)
                    close()
                }
                drawPath(wave, Brush.verticalGradient(listOf(waveC.copy(alpha = 0.10f), waveC.copy(alpha = 0.26f)), startY = top - amp, endY = size.height))
            },
    ) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(iconFor(e.category), tile = Bg.Tint, ink = Bg.Accent, size = 34.dp)
                Spacer(Modifier.weight(1f))
                if (hasBudget) Text("${e.percentUsed}%", Modifier.background(if (e.over) Bg.WarnBg else Bg.Tint, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = if (e.over) Bg.WarnInk else Bg.Accent, maxLines = 1)
            }
            Spacer(Modifier.weight(1f))
            Text(tr(e.label), fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 13.sp, color = Bg.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val big = when {
                !hasBudget -> Fmt.rsWhole(e.spent)
                e.over -> tr("{0} over", Fmt.rsWhole(-e.left))
                else -> tr("{0} left", Fmt.rsWhole(e.left))
            }
            Text(big, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = if (e.over) Bg.WarnInk else Bg.Ink,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(e.usual?.takeIf { hasBudget }?.let { tr("of {0}", Fmt.rsWhole(it)) } ?: tr("This month"), fontFamily = Poppins, fontSize = 12.sp, color = Bg.Muted, maxLines = 1)
        }
    }
}
