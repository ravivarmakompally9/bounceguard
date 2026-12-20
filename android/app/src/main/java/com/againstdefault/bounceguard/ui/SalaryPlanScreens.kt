package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.ui.components.Illustration
import com.againstdefault.bounceguard.ui.i18n.tr

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.data.BillAnswers
import com.againstdefault.bounceguard.engine.FreshStart
import com.againstdefault.bounceguard.engine.PlanChoice
import com.againstdefault.bounceguard.engine.SalaryPlanner
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.HeroCard
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.Switch
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins

private fun k(p: Long): String = (p / 100).let { r -> if (r >= 1000) "₹" + (if (r % 1000 >= 100) "%.1f".format(r / 1000.0) else "${r / 1000}") + "k" else "₹$r" }

/** Pot colour (segment), its pastel tile and icon. */
private val POT_COLORS = mapOf(
    "emis" to Bg.Ink, "rent" to Bg.Muted, "bills" to Bg.Ink.copy(alpha = 0.3f),
    "goal" to Bg.AccentDeep, "buffer" to Bg.Accent.copy(alpha = 0.5f), "free" to Bg.Accent,
)
private val POT_TILES = mapOf("emis" to Bg.Tint, "rent" to Bg.Tint, "bills" to Bg.Tint, "goal" to Bg.Tint, "buffer" to Bg.Tint, "free" to Bg.Tint)
private val POT_ICONS = mapOf("emis" to "card", "rent" to "home", "bills" to "bills", "goal" to "goals", "buffer" to "shield", "free" to "wallet")

/** Salary-Day Plan (spec 13, frame SalaryPlan). */
@Composable
fun SalaryPlanScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit, onRules: () -> Unit, onTriage: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    val ctx = LocalContext.current
    val sal = s.salary ?: run { BgCard { Text(tr("No salary SMS found yet. The plan appears the day your salary arrives."), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink) }; return }
    val day = sal.lastDate(s.today)
    val saved = answers.planChoice(day) ?: PlanChoice()
    val base = SalaryPlanner.plan(s)!!
    var goalPot by remember(day) { mutableFloatStateOf(((saved.goalPot ?: base.pot("goal")!!.amount) / 100).toFloat()) }
    var bufferPot by remember(day) { mutableFloatStateOf(((saved.bufferPot ?: base.pot("buffer")!!.amount) / 100).toFloat()) }
    val choice = PlanChoice(rupees(goalPot.toLong()), rupees(bufferPot.toLong()), saved.locked)
    val plan = SalaryPlanner.plan(s, choice)!!
    val locked = saved.locked
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader("${Fmt.dayShort(day)} ${Fmt.dm(day)} · ${plan.account.label}", tr("Salary plan"), onBack)
        HeroCard(Modifier.rise(30)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f)) {
                    Box(Modifier.size(48.dp).background(Bg.White, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { BgIcon(if (locked) "lock" else "bank", Bg.Ink, 24.dp) }
                    Spacer(Modifier.height(8.dp))
                    Text(tr("Salary"), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
                    Text(Fmt.rsWhole(plan.salary), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 36.sp, color = Bg.Ink)
                }
                Illustration(R.drawable.img_salary, 120.dp, Modifier.width(120.dp))
            }
        }
        BgCard(Modifier.rise(70), padding = 12.dp) {
            // one segmented bar, then a tile per pot
            val total = plan.pots.sumOf { it.amount.coerceAtLeast(0) }.coerceAtLeast(1)
            Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(7.dp)), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                plan.pots.filter { it.amount > 0 }.forEach { p ->
                    val f by animateFloatAsState(p.amount.toFloat() / total, tween(500), label = p.id)
                    Box(Modifier.weight(f.coerceAtLeast(0.001f)).fillMaxHeight().background(POT_COLORS[p.id] ?: Bg.Ink))
                }
            }
            Spacer(Modifier.height(12.dp))
            plan.pots.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { p ->
                        Column(Modifier.weight(1f).background(POT_TILES[p.id] ?: Bg.Tint, RoundedCornerShape(18.dp)).padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Box(Modifier.size(30.dp).background(Bg.White, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                                BgIcon(POT_ICONS[p.id] ?: "wallet", POT_COLORS[p.id] ?: Bg.Ink, 16.dp)
                            }
                            Text(k(p.amount), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Bg.Ink, maxLines = 1)
                            Text(tr(p.label), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Soft, maxLines = 1)
                        }
                    }
                    repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth().background(if (plan.free >= 0) Bg.Tint else Bg.ShortBg, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(if (plan.free >= 0) tr("Free to spend") else tr("Short by"), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Deep)
                Text(Fmt.rsWhole(if (plan.free >= 0) plan.free else plan.gap), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = if (plan.free >= 0) Bg.AccentDeep else Bg.ShortInk)
            }
            if (plan.free < 0) Text(tr("Salary is smaller than the bills. See which to keep first ›"), Modifier.padding(top = 8.dp).pressable(onTriage),
                fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.ShortInk)
        }
        BgCard(Modifier.rise(110), padding = 14.dp) {
            PotSlider(tr("{0} pot", s.profile.goals.firstOrNull()?.name?.let { tr(it) } ?: tr("Goals")), goalPot, 0f, (plan.salary / 100 / 4).toFloat(), Bg.AccentDeep, !locked) { goalPot = it }
            Spacer(Modifier.height(6.dp))
            PotSlider(tr("Buffer pot{0}", ""), bufferPot, 0f, (plan.salary / 100 / 5).toFloat(), Bg.SafeInk, !locked) { bufferPot = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(if (locked) tr("Unlock") else tr("Lock plan"), Modifier.weight(1.2f)) {
                answers.setPlanChoice(day, choice.copy(locked = !locked))
                Toast.makeText(ctx, if (!locked) tr("Plan locked. Free to spend now leaves these pots out.") else tr("Plan unlocked."), Toast.LENGTH_SHORT).show()
            }
            SecondaryButton(tr("Reminders"), Modifier.weight(1f), onRules)
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun PotSlider(label: String, value: Float, min: Float, max: Float, color: Color, enabled: Boolean, onChange: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
        Text(Fmt.rsWhole(rupees(value.toLong())), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = color)
    }
    Slider(value = value, onValueChange = { onChange((it / 100).toInt() * 100f) }, enabled = enabled, valueRange = min..maxOf(max, value),
        colors = SliderDefaults.colors(thumbColor = color, activeTrackColor = color, inactiveTrackColor = Bg.Line),
        interactionSource = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
        thumb = { com.againstdefault.bounceguard.ui.components.RoundThumb(enabled) })
}

/** If-then reminders and fresh-start prompts (spec 13.3, frame SalaryRules). */
@Composable
fun SalaryRulesScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit, onTryNow: (String) -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var amt by remember { mutableStateOf("") }
    var what by remember { mutableStateOf("savings") }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Salary plan"), tr("Reminders"), onBack)
        BgCard(Modifier.rise(30)) {
            Text(tr("If-then reminders"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Bg.Ink)
            Spacer(Modifier.height(10.dp))
            if (answers.rules.isEmpty()) Text(tr("None yet. Add one below, or say: \"salary vachaka 3,000 savings ki move cheyyamani gurthu cheyyi\"."),
                fontFamily = Poppins, fontSize = 16.sp, color = Bg.Muted)
            answers.rules.forEach { r ->
                Row(verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("IF", Modifier.background(Bg.Ink, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                            Text(tr("Salary arrives"), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink)
                        }
                        Row(Modifier.fillMaxWidth().background(Bg.SafeBg, RoundedCornerShape(12.dp)).padding(10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(tr("THEN"), Modifier.background(Bg.SafeInk, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 2.dp), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color.White)
                            Text(tr("Remind me to {0}{1}", r.text, r.amount?.let { "" } ?: ""), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Ink)
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Switch(r.enabled, { answers.toggleRule(r.id) }, onColor = Bg.Accent)
                }
                Text(tr("Try it now"), Modifier.padding(top = 6.dp, bottom = 10.dp).pressable({ onTryNow(r.text) }),
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = Bg.AccentDeep)
            }
            if (adding) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(tr("Move ₹"), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink)
                    Box(Modifier.width(90.dp).background(Bg.Tint, RoundedCornerShape(10.dp)).padding(8.dp)) {
                        BasicTextField(amt, { amt = it.filter(Char::isDigit).take(7) }, singleLine = true, textStyle = TextStyle(fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                    }
                    Text("to", fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink)
                    Box(Modifier.weight(1f).background(Bg.Tint, RoundedCornerShape(10.dp)).padding(8.dp)) {
                        BasicTextField(what, { what = it.take(20) }, singleLine = true, textStyle = TextStyle(fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink))
                    }
                }
                Spacer(Modifier.height(8.dp))
                PrimaryButton(tr("Save rule"), Modifier.fillMaxWidth()) {
                    amt.toLongOrNull()?.takeIf { it > 0 }?.let { answers.addRule(tr("move {0} to {1}", Fmt.rsWhole(rupees(it)), what), rupees(it)); adding = false; amt = "" }
                }
            } else Box(Modifier.fillMaxWidth().height(46.dp).border(1.dp, Bg.Line, RoundedCornerShape(16.dp)).pressable({ adding = true }), contentAlignment = Alignment.Center) {
                Text(tr("+ New rule"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Maroon)
            }
        }
        Row(Modifier.fillMaxWidth().rise(80).background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius)).padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(40.dp).background(Bg.WarnBg, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { BgIcon("spark", Bg.WarnInk, 20.dp) }
            Column {
                val why = FreshStart.reason(s.today, s.salary?.lastDate(s.today))
                Text(if (why != null) tr("{0}: fresh start.", why) else tr("New month, fresh start."), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
            }
        }
    }
}
