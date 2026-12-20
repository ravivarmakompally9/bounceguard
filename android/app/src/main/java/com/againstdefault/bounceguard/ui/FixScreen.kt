package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.tr

import android.widget.Toast
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.HeroCard
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.alerts.BankApps
import com.againstdefault.bounceguard.alerts.FixState
import com.againstdefault.bounceguard.engine.BillKind
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.Pill
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins

/** The fix card (spec 11.3.3), or debit triage when no account has enough (11.3.4). */
@Composable
fun FixScreen(s: Snapshot, fixState: FixState, onBack: () -> Unit, onRemind: () -> Unit) {
    val ctx = LocalContext.current
    val sf = s.forecast.shortfalls.firstOrNull()
    val fix = s.forecast.fix
    @Suppress("UNUSED_VARIABLE") val v by fixState.version.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(sf?.let { "${tr(it.bill.name)} · ${Fmt.wdm(it.due)}" } ?: tr("EMI Guard"), tr("The fix"), onBack)
        if (sf == null) {
            BgCard { Text(tr("Every bill in the next 35 days is covered."), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink) }
            return@Column
        }
        if (fix == null) { Triage(s); return@Column }
        val action = fixState.action(sf)
        HeroCard(Modifier.rise(40)) {
            Row(Modifier.background(Bg.WarnBg, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BgIcon("clock", Bg.WarnInk, 16.dp)
                Text("${Fmt.deadline(fix.deadline)} · ${Fmt.timeLeft(s.now, fix.deadline)}", fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Bg.WarnInk)
            }
            Spacer(Modifier.height(10.dp))
            Text(Fmt.rs(fix.amount), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 44.sp, letterSpacing = (-1).sp, color = Bg.Ink)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountTile(tr("FROM"), fix.from.bank, Fmt.rs(fix.fromBalance), Bg.Tint, Bg.SafeInk, Modifier.weight(1f))
                Column(Modifier.width(56.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    BgIcon("chev", Bg.Ink, 22.dp, 2.2f)
                    Spacer(Modifier.height(4.dp))
                    FlowBar()
                }
                AccountTile(tr("TO"), fix.to.bank, Fmt.rs(fix.toBalance), Bg.ShortBg, Bg.ShortInk, Modifier.weight(1f), end = true)
            }
            val mab = fix.mab
            if (fix.keepsMab == false && mab != null) {
                Spacer(Modifier.height(10.dp))
                Text(tr("! This move takes {0}'s monthly average below {1}. Move less or use another account.", fix.from.bank, Fmt.rs(mab)).removePrefix("!").trim(),
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp, color = Bg.ShortInk)
            }
            Spacer(Modifier.height(8.dp))
            CxExpand(tr("Why?")) {
                CxNote(tr("{0} {1} + {2} safety buffer − {3} already there = {4}", Fmt.rs(sf.bill.amount), if (sf.bill.kind == BillKind.EMI) "EMI" else "bill", Fmt.rs(s.profile.safetyBuffer), Fmt.rs(sf.balanceDayBefore), Fmt.rs(sf.amount)) +
                    if (fix.keepsMab == true && mab != null) "\n" + tr("✓ {0} keeps this month's average above the {1} you entered", fix.from.bank, Fmt.rs(mab)).removePrefix("✓").trim() else "")
            }
        }
        when (action) {
            FixState.Action.DONE -> BgCard { Text(tr("Marked as moved. We'll check the next {0} balance SMS to confirm.", fix.to.bank), fontFamily = Poppins, fontSize = 16.sp, color = Bg.SafeInk) }
            FixState.Action.NOT_NEEDED -> BgCard { Text(tr("Okay, no more alerts for this one."), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft) }
            else -> Unit
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(tr("Open {0} app", fix.from.bank), Modifier.weight(1f)) { BankApps.open(ctx, fix.from.bank) }
            SecondaryButton(tr("Done, I moved it"), Modifier.weight(1f)) { fixState.set(sf, FixState.Action.DONE, System.currentTimeMillis()) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SecondaryButton(tr("Remind me tonight"), Modifier.weight(1f)) { onRemind(); Toast.makeText(ctx, tr("We'll remind you at 8 pm."), Toast.LENGTH_SHORT).show() }
            SecondaryButton(tr("Not needed"), Modifier.weight(1f)) { fixState.set(sf, FixState.Action.NOT_NEEDED, System.currentTimeMillis()) }
        }
    }
}

@Composable
private fun AccountTile(label: String, bank: String, balance: String, bg: Color, ink: Color, modifier: Modifier, end: Boolean = false) {
    Column(modifier.background(bg, RoundedCornerShape(18.dp)).padding(12.dp), horizontalAlignment = if (end) Alignment.End else Alignment.Start) {
        Box(Modifier.size(34.dp).background(Bg.White, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { BgIcon("bank", ink, 18.dp) }
        Spacer(Modifier.height(6.dp))
        Text(label, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp, color = Bg.Muted)
        Text(bank, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Bg.Ink)
        Text(balance, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = ink)
    }
}

/** The moving dashed bar between the two accounts (the frames' .flow). */
@Composable
private fun FlowBar() {
    val t = rememberInfiniteTransition(label = "flow")
    val phase by t.animateFloat(0f, 20f, infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    Canvas(Modifier.width(48.dp).height(5.dp)) {
        drawLine(Bg.Line, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, StrokeCap.Round)
        drawLine(Bg.Accent, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), size.height, StrokeCap.Butt,
            PathEffect.dashPathEffect(floatArrayOf(12f, 8f), -phase * 1f))
    }
}

@Composable
private fun Triage(s: Snapshot) {
    val t = s.forecast.triage ?: return
    HeroCard(Modifier.rise(40)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(44.dp).background(Bg.ShortBg, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { BgIcon("alert", Bg.ShortInk, 22.dp) }
            Text(Fmt.rs(t.shortBy), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 36.sp, color = Bg.ShortInk)
        }
        Spacer(Modifier.height(6.dp))
        Text(tr("Money is short by {0}. Keep it for:", Fmt.rs(t.shortBy)), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
    }
    BgCard(Modifier.rise(80), padding = 14.dp) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            t.order.forEachIndexed { i, b ->
                val (icon, tile) = kindLook(b.kind)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(26.dp).background(Bg.Ink, CircleShape), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = androidx.compose.ui.graphics.Color.White)
                    }
                    CxTile(icon, tile, size = 38.dp)
                    Text(tr(b.name), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink, maxLines = 1)
                    Text(Fmt.rs(b.amount), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Bg.Ink)
                }
            }
            CxExpand(tr("Why?")) {
                CxNote(t.order.mapIndexed { i, b ->
                    val why = when (b.kind) {
                        BillKind.EMI -> tr("fee + credit score · an EMI can't be paused")
                        BillKind.CARD -> tr("pay at least the minimum due")
                        BillKind.INSURANCE -> tr("policy can lapse")
                        BillKind.RENT -> tr("your home")
                        BillKind.SIP -> tr("fee; skipping needs about 7 days' notice")
                        BillKind.SUBSCRIPTION -> tr("nothing lost · pause it in your UPI app")
                        else -> ""
                    }
                    "${i + 1}. ${tr(b.name)}: $why"
                }.joinToString("\n"))
            }
        }
    }
}
