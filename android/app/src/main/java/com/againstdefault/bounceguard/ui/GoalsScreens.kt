package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.tr

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.alerts.AlertTexts
import com.againstdefault.bounceguard.data.BillAnswers
import com.againstdefault.bounceguard.engine.CheckIn
import com.againstdefault.bounceguard.engine.Goal
import com.againstdefault.bounceguard.engine.GoalMath
import com.againstdefault.bounceguard.engine.Merchants
import com.againstdefault.bounceguard.engine.Paise
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.engine.WeekSummary
import com.againstdefault.bounceguard.engine.rupees
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.LinkCard
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.SecondaryButton
import com.againstdefault.bounceguard.ui.components.Segmented
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.askAbout
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import com.againstdefault.bounceguard.voice.Speaker
import java.time.LocalDate
import kotlin.random.Random

// ---------------------------------------------------------------- Goals

@Composable
fun GoalsScreen(s: Snapshot, answers: BillAnswers, top: @Composable () -> Unit = {}, onCheckin: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    var adding by remember { mutableStateOf(false) }
    var celebrate by remember { mutableStateOf<Goal?>(null) }
    val goals = s.profile.goals
    val streak = remember(s) { CheckIn.streak(s.ledger.events, s.profile, s.now) }
    val last = GoalMath.lastCheckin(s.now)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.rise(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Goals"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Bg.Ink)
                Text(tr("{0} of {1} goals", goals.size, GoalMath.MAX_ACTIVE), Modifier.background(Bg.AccentSoft, RoundedCornerShape(12.dp)).padding(horizontal = 10.dp, vertical = 4.dp),
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Bg.SafeInk)
            }
            com.againstdefault.bounceguard.ui.components.Illustration(R.drawable.ill_goals, 96.dp, Modifier.width(120.dp))
        }
        top()
        goals.forEachIndexed { i, g -> GoalCard(s, g, answers, if (i == 0) streak else null, i) { celebrate = g } }
        if (goals.isEmpty()) BgCard {
            com.againstdefault.bounceguard.ui.components.Illustration(R.drawable.ill_target, 140.dp)
            Spacer(Modifier.height(8.dp))
            Text(tr("No goal yet. Add one: a trip, a bike, an emergency fund."), Modifier.fillMaxWidth(), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink, textAlign = TextAlign.Center)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).height(50.dp).background(Bg.White, RoundedCornerShape(Bg.ButtonRadius))
                .border(1.dp, Bg.Line, RoundedCornerShape(Bg.ButtonRadius)).pressable({ if (goals.size < GoalMath.MAX_ACTIVE) adding = !adding }),
                contentAlignment = Alignment.Center) {
                Text(if (goals.size < GoalMath.MAX_ACTIVE) tr("+ Add a goal") else tr("3 goals is the limit"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
            }
            SecondaryButton(tr("Preview celebration"), Modifier.weight(1f)) { celebrate = goals.firstOrNull() }
        }
        if (adding) AddGoalCard(s.today) { answers.addGoal(it); adding = false }
        LinkCard("calendar", tr("Sunday check-in"), "${Fmt.dayShort(last.toLocalDate())} ${Fmt.dm(last.toLocalDate())} · 7 pm", onClick = onCheckin)
    }
    celebrate?.let { g -> Celebration(g, com.againstdefault.bounceguard.ui.i18n.I18n.lang) { celebrate = null } }
}

@Composable
private fun GoalCard(s: Snapshot, g: Goal, answers: BillAnswers, streak: List<Boolean>?, index: Int, onReached: () -> Unit) {
    val ctx = LocalContext.current
    val pct = GoalMath.percent(g)
    val monthly = g.monthly
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri: Uri? ->
        uri?.let { runCatching { ctx.contentResolver.takePersistableUriPermission(it, Intent.FLAG_GRANT_READ_URI_PERMISSION) }; answers.setPhoto(g.name, it.toString()) }
    }
    val photo = rememberPhoto(g.photoUri)
    var some by remember { mutableStateOf(false) }
    LaunchedEffect(GoalMath.reached(g)) { if (GoalMath.reached(g)) onReached() }
    Column(Modifier.fillMaxWidth().rise(40 + index * 60).askAbout(tr("How is my {0} goal?", tr(g.name))).shadow(16.dp, RoundedCornerShape(Bg.CardRadius), ambientColor = Bg.Ink.copy(alpha = 0.13f))
        .background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius)).clip(RoundedCornerShape(Bg.CardRadius))) {
        // photo header
        Box(Modifier.fillMaxWidth().height(150.dp).pressable({ picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })) {
            if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else if ("goa" in g.name.lowercase()) Image(painterResource(R.drawable.goal_goa), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            else Box(Modifier.fillMaxSize().background(Bg.HeroBrush), contentAlignment = Alignment.TopCenter) {
                com.againstdefault.bounceguard.ui.components.Illustration(listOf(R.drawable.ill_savings, R.drawable.ill_budgeting, R.drawable.ill_target)[index % 3], 104.dp, Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(32.dp).background(Color.White.copy(alpha = 0.9f), CircleShape), contentAlignment = Alignment.Center) {
                BgIcon(if (photo == null) "plus" else "settings", Bg.Ink, 18.dp)
            }
            Row(Modifier.align(Alignment.BottomStart).padding(10.dp).fillMaxWidth().background(Bg.Ink.copy(alpha = 0.7f), RoundedCornerShape(14.dp)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(tr(g.name), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = Color.White)
                    Text(tr("by {0} {1} {2}", g.byDate.dayOfMonth, g.byDate.month.getDisplayName(java.time.format.TextStyle.SHORT, com.againstdefault.bounceguard.ui.i18n.I18n.locale), g.byDate.year), fontFamily = Poppins, fontSize = 14.sp, color = Color.White.copy(alpha = 0.9f))
                }
                Text("$pct%", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Color.White)
            }
        }
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(Fmt.rsWhole(g.saved), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = Bg.Ink)
                Text(tr(" of {0}", Fmt.rsWhole(g.target)), Modifier.weight(1f).padding(bottom = 3.dp), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
                Text(tr("{0} left", Fmt.rsWhole(GoalMath.left(g))), Modifier.padding(bottom = 3.dp), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
            }
            GoalBar(pct / 100f, ((g.saved + monthly - g.savedThisMonth).toFloat() / g.target).coerceAtMost(1f))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(30.dp).background(Bg.Tint, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) { BgIcon("calendar", Bg.Ink, 16.dp) }
                Text(Fmt.rsWhole(monthly), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = Bg.Ink)
                Text(tr("a month"), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
            }
            if (GoalMath.datePassed(g, s.today)) Text(tr("The date has passed. Extend the date or lower the amount?"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.ShortInk)
            if (!answers.answeredThisMonth(g.name, s.today) && monthly > 0) {
                Text(tr("Did you put {0} aside for {1} this month?", Fmt.rsWhole(monthly), tr(g.name).substringBefore(tr(" trip"))), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
                if (!some) Segmented(listOf(tr("Yes"), tr("Some"), tr("No")), -1, { i ->
                    when (i) { 0 -> answers.addSave(g.name, s.today, monthly); 1 -> some = true; else -> answers.answerNo(g.name, s.today) }
                }, Modifier.fillMaxWidth(), fill = true)
                else AmountEntry(tr("How much?")) { answers.addSave(g.name, s.today, it); some = false }
            } else if (g.savedThisMonth > 0) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { BgIcon("check", Bg.SafeInk, 18.dp); Text(Fmt.rsWhole(g.savedThisMonth), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.SafeInk) }
        }
        streak?.let { st ->
            Row(Modifier.fillMaxWidth().background(Bg.SafeBg).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                BgIcon("trend_up", Bg.SafeInk, 18.dp)
                Text(tr("{0} of {1} weeks", st.count { it }, st.size), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.SafeInk)
                st.forEach { on -> Box(Modifier.size(12.dp).then(if (on) Modifier.background(Bg.Green, CircleShape) else Modifier.border(2.dp, Bg.Green, CircleShape))) }
            }
        }
    }
}

@Composable
private fun GoalBar(done: Float, withThisMonth: Float) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(done) { grow.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    BoxWithConstraints(Modifier.fillMaxWidth().height(20.dp), contentAlignment = Alignment.CenterStart) {
        Canvas(Modifier.fillMaxWidth().height(8.dp)) {
            drawRoundRect(Bg.Tint, cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
            // this month's share: striped
            val x0 = size.width * done * grow.value; val x1 = size.width * withThisMonth * grow.value
            var x = x0
            while (x < x1) { drawLine(Bg.Accent.copy(alpha = 0.5f), Offset(x, size.height), Offset((x + size.height).coerceAtMost(x1), 0f), 3f); x += 7f }
            drawRoundRect(Brush.horizontalGradient(listOf(Bg.Accent, Bg.AccentDeep)), size = androidx.compose.ui.geometry.Size(x0, size.height),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(8f, 8f))
        }
        Box(Modifier.offset(x = maxWidth * done * grow.value - 10.dp).size(20.dp).background(Bg.White, CircleShape).border(4.dp, Bg.Accent, CircleShape))
    }
}

@Composable
private fun AmountEntry(hint: String, onDone: (Paise) -> Unit) {
    var t by remember { mutableStateOf("") }
    Row(Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(16.dp)).padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text("₹", fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
        Box(Modifier.weight(1f).padding(start = 4.dp)) {
            if (t.isEmpty()) Text(hint, fontFamily = Poppins, fontSize = 17.sp, color = Bg.Muted)
            BasicTextField(t, { t = it.filter(Char::isDigit).take(8) }, singleLine = true, textStyle = TextStyle(fontFamily = Poppins, fontSize = 18.sp, color = Bg.Ink),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        }
        Box(Modifier.width(70.dp).height(40.dp).background(Bg.Ink, RoundedCornerShape(14.dp)).pressable({ t.toLongOrNull()?.takeIf { it > 0 }?.let { onDone(rupees(it)) } }),
            contentAlignment = Alignment.Center) { Text(tr("Save"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Color.White) }
    }
}

@Composable
private fun AddGoalCard(today: LocalDate, onAdd: (BillAnswers.NewGoal) -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var by by remember { mutableStateOf(today.plusMonths(6)) }
    BgCard(Modifier.rise()) {
        Text(tr("New goal"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Bg.Ink)
        Spacer(Modifier.height(10.dp))
        Field(tr("Name, e.g. New bike"), name) { name = it.take(24) }
        Spacer(Modifier.height(8.dp))
        Field(tr("Target in ₹, e.g. 60000"), amount, number = true) { amount = it.filter(Char::isDigit).take(8) }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(14.dp)).pressable({
            DatePickerDialog(ctx, { _, y, m, d -> by = LocalDate.of(y, m + 1, d) }, by.year, by.monthValue - 1, by.dayOfMonth).show()
        }).padding(14.dp)) { Text(tr("By {0} {1}", Fmt.wdm(by), by.year), Modifier.weight(1f), fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink); BgIcon("calendar", Bg.Ink, 18.dp) }
        val target = amount.toLongOrNull()
        if (target != null && target > 0) {
            val g = Goal(name.ifBlank { tr("Goal") }, rupees(target), 0, by, 0)
            Text(tr("{0} a month to reach {1} by {2}.", Fmt.rsWhole(GoalMath.monthlyNeeded(g, today)), tr(g.name), by.month.getDisplayName(java.time.format.TextStyle.FULL, com.againstdefault.bounceguard.ui.i18n.I18n.locale)),
                Modifier.padding(top = 8.dp), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.SafeInk)
        }
        Spacer(Modifier.height(10.dp))
        PrimaryButton(tr("Add goal"), Modifier.fillMaxWidth()) { if (name.isNotBlank() && target != null && target > 0) onAdd(BillAnswers.NewGoal(name.trim(), rupees(target), by.toEpochDay())) }
    }
}

@Composable
private fun Field(hint: String, value: String, number: Boolean = false, onChange: (String) -> Unit) {
    Box(Modifier.fillMaxWidth().background(Bg.Tint, RoundedCornerShape(14.dp)).padding(14.dp)) {
        if (value.isEmpty()) Text(hint, fontFamily = Poppins, fontSize = 17.sp, color = Bg.Muted)
        BasicTextField(value, onChange, singleLine = true, textStyle = TextStyle(fontFamily = Poppins, fontSize = 17.sp, color = Bg.Ink),
            keyboardOptions = KeyboardOptions(keyboardType = if (number) KeyboardType.Number else KeyboardType.Text), modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun rememberPhoto(uri: String?): ImageBitmap? {
    val ctx = LocalContext.current
    var bmp by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        bmp = uri?.let { u -> runCatching {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(ctx.contentResolver, Uri.parse(u))) { d, info, _ ->
                    val scale = (1200f / maxOf(info.size.width, info.size.height)).coerceAtMost(1f)
                    d.setTargetSize((info.size.width * scale).toInt(), (info.size.height * scale).toInt())
                }.asImageBitmap()
            }
        }.getOrNull() }
    }
    return bmp
}

// ---------------------------------------------------------------- Celebration

@Composable
private fun Celebration(g: Goal, lang: String, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val speaker = remember { Speaker(ctx) }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    val line = when (lang) {
        "te" -> "అభినందనలు! ${tr(g.name)} కోసం ${Fmt.rsWhole(g.target)} పూర్తయింది. మీరు సాధించారు!"
        "hi" -> "बधाई हो! ${tr(g.name)} के लिए ${Fmt.rsWhole(g.target)} पूरे हो गए। आपने कर दिखाया!"
        else -> tr("You did it! {0} saved for {1}.", Fmt.rsWhole(g.target), tr(g.name))
    }
    LaunchedEffect(Unit) { speaker.speak(lang, line) }
    val photo = rememberPhoto(g.photoUri)
    val t = rememberInfiniteTransition(label = "confetti")
    val fall by t.animateFloat(0f, 1f, infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Restart), label = "fall")
    val bits = remember { List(60) { Triple(Random.nextFloat(), Random.nextFloat(), listOf(Bg.Maroon, Bg.Amber, Bg.Green, Bg.Accent).random()) } }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Bg.PageBrush).pressable(onClose)) {
            Canvas(Modifier.fillMaxSize()) {
                bits.forEach { (x, y0, c) ->
                    val y = ((y0 + fall) % 1f) * size.height
                    drawRoundRect(c, Offset(x * size.width, y), androidx.compose.ui.geometry.Size(10f, 18f), androidx.compose.ui.geometry.CornerRadius(3f, 3f))
                }
            }
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(28.dp))) {
                    if (photo != null) Image(photo, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                    else Image(painterResource(R.drawable.goal_goa), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
                Spacer(Modifier.height(12.dp))
                com.againstdefault.bounceguard.ui.components.Illustration(R.drawable.img_celebrate, 180.dp)
                Spacer(Modifier.height(8.dp))
                Text(tr("Goal reached!"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 34.sp, color = Bg.Ink)
                Text(line, fontFamily = Poppins, fontSize = 18.sp, lineHeight = 29.sp, color = Bg.Soft, textAlign = TextAlign.Center)
                Spacer(Modifier.height(24.dp))
                PrimaryButton(tr("Close"), Modifier.fillMaxWidth(), onClose)
            }
        }
    }
}

// ---------------------------------------------------------------- Sunday check-in

private val CAT_WORDS = mapOf(
    Merchants.Category.FOOD to Triple("Food", "ఫుడ్", "खाने"), Merchants.Category.GROCERY to Triple("Groceries", "కిరాణా", "किराने"),
    Merchants.Category.TRAVEL to Triple("Travel", "ప్రయాణం", "सफ़र"), Merchants.Category.SHOPPING to Triple("Shopping", "షాపింగ్", "शॉपिंग"),
    Merchants.Category.FUEL to Triple("Fuel", "పెట్రోల్", "पेट्रोल"), Merchants.Category.VEHICLE to Triple("Vehicle", "వాహనం", "गाड़ी"),
)

/** The check-in line: fixed templates in 3 languages × 3 tones (spec 14.3); every number comes from the engines. */
fun checkinLine(lang: String, tone: String, w: WeekSummary, s: Snapshot): String {
    val g = s.profile.goals.firstOrNull()
    val goal = g?.name?.let { tr(it) }?.substringBefore(tr(" trip")) ?: ""
    val pct = g?.let { GoalMath.percent(it) } ?: 0
    val rs = { p: Paise -> Fmt.rsWhole(p) }
    val cat = w.topCategory?.let { CAT_WORDS[it] }
    val catAmt = rs(w.topCategoryAmount); val half = rs((w.topCategoryAmount / 2 / 10_000) * 10_000)
    val double = w.usualCategoryWeek > 0 && w.topCategoryAmount >= 2 * w.usualCategoryWeek
    val fix = s.forecast.fix
    val sf = fix?.shortfall
    val day = sf?.due?.dayOfWeek
    val bill = sf?.bill?.name?.let { if (lang == "en") it else tr(it) }
    return when (lang) {
        "te" -> {
            val d = day?.let { AlertTexts.te[it] }
            val bills = if (w.nextWeekBillCount > 0) " వచ్చే వారం ${w.nextWeekBillCount} బిల్లులు, మొత్తం ${rs(w.nextWeekBills)}." else ""
            val alert = bills + if (sf != null && fix != null) " ${d} ${bill} ఉంది, ముందు ${fix.to.bank} కి ${rs(fix.amount)} వేయండి." else ""
            when (tone) {
                "strict" -> "ఈ వారం ${cat?.second ?: "ఖర్చు"} కి $catAmt${if (double) ", మామూలు కంటే రెట్టింపు" else ""}. వచ్చే వారం $half లోపు ఉంచండి.$alert"
                "funny" -> "ఈ వారం ${w.topMerchant ?: cat?.second} కి $catAmt? $goal ఏడుస్తోంది!$alert"
                else -> "ఈ వారం ${rs(w.moneyOut)} ఖర్చు అయింది. $goal $pct% పూర్తయింది, బాగుంది.$alert"
            }
        }
        "hi" -> {
            val d = day?.let { AlertTexts.hi[it] }
            val bills = if (w.nextWeekBillCount > 0) " अगले हफ़्ते ${w.nextWeekBillCount} बिल, कुल ${rs(w.nextWeekBills)}।" else ""
            val alert = bills + if (sf != null && fix != null) " ${d} को ${bill} है, पहले ${fix.to.bank} में ${rs(fix.amount)} डालिए।" else ""
            when (tone) {
                "strict" -> "इस हफ़्ते ${cat?.third ?: "खर्च"} पर $catAmt${if (double) ", आम से दोगुना" else ""}। अगले हफ़्ते $half से कम रखिए।$alert"
                "funny" -> "इस हफ़्ते ${w.topMerchant ?: cat?.third} पर $catAmt? $goal रो रहा है!$alert"
                else -> "इस हफ़्ते ${rs(w.moneyOut)} खर्च हुए। $goal $pct% पूरा हो गया, बढ़िया।$alert"
            }
        }
        else -> {
            val d = day?.let { AlertTexts.en(it) }
            val bills = if (w.nextWeekBillCount > 0) (if (w.nextWeekBillCount == 1) tr(" Next week: 1 bill, {0}.", rs(w.nextWeekBills)) else tr(" Next week: {0} bills, {1} in all.", w.nextWeekBillCount, rs(w.nextWeekBills))) else ""
            val alert = bills + if (sf != null && fix != null) tr(" {0} lands {1}, so feed {2} {3} first.", bill, d, fix.to.bank, rs(fix.amount)) else ""
            when (tone) {
                "strict" -> tr("{0} {1} this week{2}. Keep it under {3} next week.{4}", cat?.first?.let { tr(it) } ?: tr("Spending"), catAmt, if (double) tr(", double your usual") else "", half, alert)
                "funny" -> tr("{0} on {1} this week? {2} is crying.{3}", catAmt, w.topMerchant ?: cat?.first?.let { tr(it) }, goal, alert)
                else -> tr("You spent {0} this week. {1} is {2}% done, nicely going.{3}", rs(w.moneyOut), goal, pct, alert)
            }
        }
    }
}

@Composable
fun CheckinScreen(s: Snapshot, answers: BillAnswers, onBack: () -> Unit) {
    @Suppress("UNUSED_VARIABLE") val v by answers.version.collectAsState()
    val ctx = LocalContext.current
    val end = GoalMath.lastCheckin(s.now)
    val w = remember(s) { CheckIn.week(s.ledger.events, s.profile, end) }
    val tones = listOf("gentle", "strict", "funny")
    val tone = s.profile.tone
    // the app language (one language for the whole app): no separate language chips here
    val lang = AlertTexts.languages.indexOf(com.againstdefault.bounceguard.ui.i18n.I18n.lang).coerceAtLeast(0)
    var playing by remember { mutableStateOf(false) }
    val speaker = remember { Speaker(ctx) { playing = it } }
    DisposableEffect(Unit) { onDispose { speaker.shutdown() } }
    val line = checkinLine(AlertTexts.languages[lang], tone, w, s)
    val g = s.profile.goals.firstOrNull()
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("{0} {1} · 7 pm · 30 s", Fmt.dayShort(end.toLocalDate()), Fmt.dm(end.toLocalDate())), tr("Sunday check-in"), onBack)
        Segmented(listOf(tr("Gentle"), tr("Strict"), tr("Funny")), tones.indexOf(tone).coerceAtLeast(0), { answers.tone = tones[it]; speaker.stop() }, Modifier.fillMaxWidth().rise(30), fill = true)
        // voice card
        val t = rememberInfiniteTransition(label = "wave")
        val ph by t.animateFloat(0f, 6.28f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "ph")
        Column(Modifier.fillMaxWidth().rise(70).shadow(16.dp, RoundedCornerShape(Bg.HeroRadius), ambientColor = Bg.Ink.copy(alpha = 0.13f))
            .background(Bg.HeroBrush, RoundedCornerShape(Bg.HeroRadius)).border(1.dp, Color.White.copy(alpha = 0.7f), RoundedCornerShape(Bg.HeroRadius)).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(72.dp).background(Bg.Ink, CircleShape).pressable({ if (playing) speaker.stop() else speaker.speak(AlertTexts.languages[lang], line) }),
                    contentAlignment = Alignment.Center) { BgIcon(if (playing) "clock" else "play", Color.White, 28.dp) }
                Canvas(Modifier.weight(1f).height(32.dp)) {
                    val n = 28
                    for (i in 0 until n) {
                        val amp = if (playing) (0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(ph + i * 0.6f))) else (0.3f + 0.5f * kotlin.math.abs(kotlin.math.sin(i * 0.9f)))
                        val x = i * size.width / n; val h = size.height * amp
                        drawLine(Bg.Accent, Offset(x, (size.height - h) / 2), Offset(x, (size.height + h) / 2), 4f, cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    }
                }
                Text("0:30", fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
            }
            Spacer(Modifier.height(12.dp))
            Text("“$line”", fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, lineHeight = 29.sp, color = Bg.Ink)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(tr("In / out this week"), "${Fmt.rsWhole(w.moneyIn)} / ${Fmt.rsWhole(w.moneyOut)}", Modifier.weight(1f))
            StatTile(tr("Biggest spend"), w.topCategory?.let { "${CAT_WORDS[it]?.first?.let { tr(it) } ?: it.name} ${Fmt.rsWhole(w.topCategoryAmount)}" } ?: "—", Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile(tr("{0} progress", g?.name?.let { tr(it) }?.substringBefore(tr(" trip")) ?: tr("Goal")), g?.let { "${GoalMath.percent(it)}%" } ?: "—", Modifier.weight(1f))
            StatTile(tr("Next week's bills"), "${Fmt.rsWhole(w.nextWeekBills)} (${w.nextWeekBillCount})", Modifier.weight(1f))
        }
        g?.let {
            Row(Modifier.fillMaxWidth().rise(150).background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius)).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(Bg.Tint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) { BgIcon("bell", Bg.Ink, 20.dp) }
                Column {
                    Text(tr("{0} this month keeps {1} on track.", Fmt.rsWhole(it.monthly), tr(it.name).substringBefore(tr(" trip"))), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Column(modifier.rise(110).background(Bg.White, RoundedCornerShape(18.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(18.dp)).padding(12.dp)) {
        Text(label, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
        Text(value, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = Bg.Ink)
    }
}
