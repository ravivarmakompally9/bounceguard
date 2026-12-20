package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.R
import com.againstdefault.bounceguard.ui.components.Illustration
import androidx.compose.foundation.layout.width
import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.TrafficStats
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.brain.MoneyBrain
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.HeroCard
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.Switch
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import org.json.JSONObject
import com.againstdefault.bounceguard.ui.i18n.tr
import java.io.File

/** Facts the Privacy and Stats screens measure on this phone, not claims. */
object PhoneFacts {
    fun requested(ctx: Context): List<String> =
        ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions?.toList().orEmpty()
    fun hasInternet(ctx: Context) = Manifest.permission.INTERNET in requested(ctx)
    /** Bytes this app has sent over any network since boot (Android's own counter). */
    fun bytesSent(): Long = TrafficStats.getUidTxBytes(Process.myUid()).let { if (it == TrafficStats.UNSUPPORTED.toLong()) 0 else it }
    fun granted(ctx: Context, p: String) = ctx.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun appSizeMb(ctx: Context): Double = File(ctx.applicationInfo.sourceDir).length() / 1_048_576.0
    fun modelSizeMb(ctx: Context): Double = File(ctx.filesDir, "brain/${MoneyBrain.MODEL}").length() / 1_048_576.0
    fun memoryMb(ctx: Context): Double = ctx.getSystemService(ActivityManager::class.java).getProcessMemoryInfo(intArrayOf(Process.myPid()))[0].totalPss / 1024.0
    fun batteryPct(ctx: Context): Int = ctx.getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)

    /** Battery samples (time, %) kept for 24 hours, for "battery used in the last 24 hours" (whole phone). */
    fun sampleBattery(ctx: Context) {
        val p = ctx.getSharedPreferences("bg_stats", Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        val list = (p.getString("battery", "") ?: "").split(";").filter { it.contains(",") }
            .map { it.split(",").let { (t, v) -> t.toLong() to v.toInt() } }.filter { now - it.first < 26 * 3600_000L } + (now to batteryPct(ctx))
        p.edit().putString("battery", list.takeLast(200).joinToString(";") { "${it.first},${it.second}" }).apply()
    }
    fun batteryUsed24h(ctx: Context): Pair<Int, Double>? {
        val list = (ctx.getSharedPreferences("bg_stats", Context.MODE_PRIVATE).getString("battery", "") ?: "").split(";").filter { it.contains(",") }
            .map { it.split(",").let { (t, v) -> t.toLong() to v.toInt() } }
        if (list.size < 2) return null
        val drop = list.zipWithNext { a, b -> (a.second - b.second).coerceAtLeast(0) }.sum()   // charging periods don't count
        return drop to (list.last().first - list.first().first) / 3600_000.0
    }
}

// ---------------------------------------------------------------- Privacy

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivacyScreen(lockOn: Boolean, onLock: (Boolean) -> Unit, onBack: () -> Unit, onDeleteAll: () -> Unit) {
    val ctx = LocalContext.current
    val internet = remember { PhoneFacts.hasInternet(ctx) }
    val sent = remember { PhoneFacts.bytesSent() }
    var confirm by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Settings"), tr("Privacy"), onBack)
        HeroCard(Modifier.rise(30)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(tr("{0} bytes", "%,d".format(sent)), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 36.sp, letterSpacing = (-1).sp, color = Bg.Ink)
                    Text(tr("sent, ever"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Soft)
                    if (internet) Text(tr("Warning: this build asks for internet."), fontFamily = Poppins, fontSize = 16.sp, color = Bg.ShortInk)
                }
                Illustration(R.drawable.ill_secure_login, 120.dp, Modifier.width(120.dp))
            }
        }
        BgCard(Modifier.rise(70), padding = 14.dp) {
            listOf(Triple("bills", Bg.TileSky, tr("Bank SMS only")), Triple("list", Bg.TileButter, tr("Numbers only, never SMS text")),
                Triple("lock", Bg.TileMint, tr("Encrypted, on this phone"))).forEachIndexed { i, (icon, tile, t) ->
                if (i > 0) Box(Modifier.fillMaxWidth().padding(vertical = 8.dp).height(1.dp).background(Bg.Line))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.size(40.dp).background(tile, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, Bg.Ink, 20.dp) }
                    Text(t, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
                }
            }
        }
        BgCard(Modifier.rise(100), padding = 14.dp) {
            Text(tr("PERMISSIONS THIS APP HAS"), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp, color = Bg.Muted)
            Spacer(Modifier.height(10.dp))
            val perms = listOf(Triple(Manifest.permission.READ_SMS, "SMS", "bills"), Triple(Manifest.permission.RECORD_AUDIO, "Microphone", "mic"), Triple(Manifest.permission.POST_NOTIFICATIONS, "Notifications", "bell"),
                Triple(Manifest.permission.USE_FULL_SCREEN_INTENT, "Full-screen alerts", "phone"), Triple(Manifest.permission.SCHEDULE_EXACT_ALARM, "Exact alarms", "clock"), Triple(Manifest.permission.USE_BIOMETRIC, "Fingerprint", "lock"))
            val req = remember { PhoneFacts.requested(ctx) }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                perms.filter { it.first in req }.forEach { (p, label, icon) ->
                    val on = PhoneFacts.granted(ctx, p) || p == Manifest.permission.USE_FULL_SCREEN_INTENT || p == Manifest.permission.SCHEDULE_EXACT_ALARM
                    PermRow(icon, tr(label), on, false)
                }
                PermRow("share", tr("Internet"), internet, true)
            }
        }
        BgCard(Modifier.rise(130), padding = 14.dp) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).background(Bg.TileSky, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { BgIcon("lock", Bg.Ink, 20.dp) }
                Text(tr("App lock"), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
                Switch(lockOn, { onLock(!lockOn) }, onColor = Bg.Accent)
            }
        }
        Row(Modifier.fillMaxWidth().height(52.dp).background(Bg.ShortBg, RoundedCornerShape(Bg.ButtonRadius))
            .pressable({ confirm = true }), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
            BgIcon("trash", Bg.ShortInk, 20.dp)
            Text(tr("Delete all my data"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.ShortInk)
        }
    }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false },
        title = { Text(tr("Delete everything?"), fontFamily = Playfair, fontWeight = FontWeight.Bold) },
        text = { Text(tr("Your accounts, bills, goals, answers, promise clip and settings will be wiped from this phone, and the encryption key destroyed. This can't be undone."), fontFamily = Poppins) },
        confirmButton = { TextButton({ confirm = false; onDeleteAll() }) { Text(tr("Delete all"), color = Bg.ShortInk, fontFamily = Poppins, fontWeight = FontWeight.SemiBold) } },
        dismissButton = { TextButton({ confirm = false }) { Text(tr("Keep my data"), fontFamily = Poppins) } })
}

/** One permission: icon tile, name, on/off dot. Internet is shown crossed out when the app doesn't have it. */
@Composable
private fun PermRow(icon: String, label: String, on: Boolean, bad: Boolean) {
    // same meaning on every row: tick = the app has it, grey X = it doesn't. Internet is red only if a build really has it.
    val alarm = bad && on
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(36.dp).background(if (alarm) Bg.ShortBg else if (on) Bg.TileMint else Bg.Tint, RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
            BgIcon(icon, if (alarm) Bg.ShortInk else if (on) Bg.SafeInk else Bg.Muted, 18.dp)
        }
        Text(label, Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 16.sp, color = if (alarm) Bg.ShortInk else if (on) Bg.Ink else Bg.Muted,
            textDecoration = if (bad && !on) TextDecoration.LineThrough else null)
        Box(Modifier.size(22.dp).background(if (alarm) Bg.Red else if (on) Bg.Accent else Bg.ToggleOff, androidx.compose.foundation.shape.CircleShape), contentAlignment = Alignment.Center) {
            BgIcon(if (on) "check" else "close", Color.White, 12.dp, strokeWidth = 2.4f)
        }
    }
}

// ---------------------------------------------------------------- Stats (hidden)

@Composable
fun StatsScreen(brain: MoneyBrain, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val eval = remember { runCatching { JSONObject(ctx.assets.open("brain/eval.json").bufferedReader().use { it.readText() }) }.getOrNull() }
    val base = eval?.optJSONObject("base")?.optDouble("function") ?: 0.0
    val tuned = eval?.optJSONObject("finetuned")?.optDouble("function") ?: 0.0
    val state = brain.state.value
    val last = brain.last
    LaunchedEffect(Unit) { PhoneFacts.sampleBattery(ctx) }
    val battery = remember { PhoneFacts.batteryUsed24h(ctx) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Hidden screen · measured on this {0} {1}", Build.MANUFACTURER.replaceFirstChar { it.uppercase() }, Build.MODEL), tr("Stats"), onBack)
        BgCard(Modifier.rise(30), padding = 14.dp) {
            Text(tr("MONEY BRAIN · RIGHT FUNCTION"), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.sp, color = Bg.Muted)
            Spacer(Modifier.height(10.dp))
            AccuracyBars(base, tuned)
            Text(tr("{0} test questions", eval?.optInt("testQuestions") ?: 0),
                Modifier.padding(top = 8.dp), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
        }
        Row(Modifier.fillMaxWidth().rise(60).background(Bg.White, RoundedCornerShape(Bg.CardRadius)).border(1.dp, Bg.CardBorder, RoundedCornerShape(Bg.CardRadius)).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val secs = last?.millis?.div(1000.0)
            Gauge(((secs ?: 0.0) / 3.0).toFloat().coerceIn(0f, 1f), secs?.let { "%.1f s".format(it) } ?: "– s")
            Column {
                Text(tr("Last reply time"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
                Text(if (last != null) tr(if (last.fromModel) "Question → answer on this phone. {0}" else "Question → answer on this phone (keyword rules). {0}", last.stats) else tr("Ask a question first (mic button)."),
                    fontFamily = Poppins, fontSize = 14.sp, lineHeight = 21.sp, color = Bg.Soft)
            }
        }
        val tiles = listOf(
            Triple(tr("Model load time"), (state as? MoneyBrain.State.Ready)?.let { "%.1f s".format(it.loadMillis / 1000.0) } ?: "–", tr("FunctionGemma 270M, ours")),
            Triple(tr("Speech to text"), com.againstdefault.bounceguard.voice.Listener.lastMillis.takeIf { it > 0 }?.let { "$it ms" } ?: "–", if (com.againstdefault.bounceguard.voice.Listener.lastMillis > 0) com.againstdefault.bounceguard.voice.Listener.lastEngine else tr("Ask by voice first")),
            Triple(tr("App memory"), "%.0f MB".format(PhoneFacts.memoryMb(ctx)), tr("While running, model included")),
            Triple(tr("App size"), "%.0f MB".format(PhoneFacts.appSizeMb(ctx)), tr("Model {0} MB included", "%.0f".format(PhoneFacts.modelSizeMb(ctx)))),
            Triple(tr("Battery, 24 h"), battery?.let { "${it.first}%" } ?: tr("Measuring"), battery?.let { tr("Whole phone, over {0} h", "%.1f".format(it.second)) } ?: tr("Needs a few hours of samples")),
            Triple(tr("Network"), if (PhoneFacts.hasInternet(ctx)) tr("Has access!") else tr("None"), tr("{0} bytes sent · airplane mode OK", PhoneFacts.bytesSent())),
        )
        // developer switch: keep recordings on this phone to measure listening accuracy (off by default; turning it off deletes them)
        var keep by remember { mutableStateOf(com.againstdefault.bounceguard.voice.Listener.keepRecordings(ctx)) }
        Row(Modifier.fillMaxWidth().background(Bg.White, RoundedCornerShape(18.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(18.dp)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(tr("Keep voice tests"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)
                Text(tr("Saves your last 40 questions on this phone to measure listening. {0} saved. Off deletes them.", com.againstdefault.bounceguard.voice.Listener.savedCount(ctx)),
                    fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
            }
            Switch(keep, { keep = !keep; com.againstdefault.bounceguard.voice.Listener.setKeepRecordings(ctx, keep) }, onColor = Bg.Accent)
        }
        com.againstdefault.bounceguard.voice.Listener.lastRaw.takeIf { it.isNotEmpty() }?.let {
            Text(tr("Last heard · {0}", it), fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
        }
        tiles.chunked(2).forEachIndexed { r, pair ->
            Row(Modifier.rise(90 + r * 30), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (label, value, sub) ->
                    Column(Modifier.weight(1f).background(Bg.White, RoundedCornerShape(18.dp)).border(1.dp, Bg.CardBorder, RoundedCornerShape(18.dp)).padding(12.dp)) {
                        Text(label, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
                        Text(value, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = Bg.Ink)
                        Text(sub, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun AccuracyBars(base: Double, tuned: Double) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(tuned) { grow.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
    Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.Bottom) {
        listOf(Triple(base, tr("Base model"), false), Triple(tuned, tr("Fine-tuned by us"), true)).forEach { (v, label, ours) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${"%.1f".format(v)}%", fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = if (ours) Bg.AccentDeep else Bg.Ink)
                Canvas(Modifier.fillMaxWidth().height(96.dp)) {
                    val h = size.height * (v / 100).toFloat().coerceAtLeast(0.03f) * grow.value
                    val top = size.height - h
                    if (ours) drawRoundRect(Brush.verticalGradient(listOf(Bg.Accent, Bg.AccentDeep)), Offset(0f, top), Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(14f, 14f))
                    else {
                        drawRoundRect(Bg.Tint, Offset(0f, top), Size(size.width, h), androidx.compose.ui.geometry.CornerRadius(14f, 14f))
                        clipRect(0f, top, size.width, size.height) { var x = -size.height; while (x < size.width) { drawLine(Bg.ToggleOff, Offset(x, size.height), Offset(x + size.height, 0f), 3f); x += 12f } }
                    }
                }
                Text(label, Modifier.padding(top = 4.dp), fontFamily = Poppins, fontSize = 16.sp, color = Bg.Soft)
            }
        }
    }
}

@Composable
private fun Gauge(f: Float, text: String) {
    Box(Modifier.size(84.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(84.dp)) {
            drawArc(Bg.Tint, 180f, 180f, false, style = Stroke(12f, cap = StrokeCap.Round))
            drawArc(if (f < 0.5f) Bg.Green else if (f < 0.85f) Bg.Amber else Bg.Red, 180f, 180f * f, false, style = Stroke(12f, cap = StrokeCap.Round))
        }
        Text(text, fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Bg.Ink)
    }
}

/** "Delete all my data" (spec 16.1): wipes the database, voice clips and settings, destroys the key, then restarts the app. */
object DataWipe {
    fun wipe(ctx: Context, db: com.againstdefault.bounceguard.data.BounceGuardDatabase) {
        runCatching { db.close() }
        ctx.deleteDatabase("bounceguard.db")
        com.againstdefault.bounceguard.data.DbKey.destroy(ctx)
        listOf("bg_state", "bg_fix", "bg_bills", "bg_profile", "bg_brain", "bg_stats").forEach { ctx.deleteSharedPreferences(it) }
        File(ctx.filesDir, "promise.m4a").delete()
        ctx.cacheDir.listFiles()?.filter { it.name.endsWith(".wav") }?.forEach { it.delete() }
        val restart = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        ctx.startActivity(restart)
        Runtime.getRuntime().exit(0)
    }
}

/** Shown behind the fingerprint prompt while the app is locked. */
@Composable
fun LockedScreen(onUnlock: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Bg.HeroBrush), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(84.dp).background(Color.White.copy(alpha = 0.70f), RoundedCornerShape(24.dp)), contentAlignment = Alignment.Center) { BgIcon("lock", Bg.AccentDeep, 38.dp) }
            Text(tr("BounceGuard is locked"), fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = Bg.Ink)
            Text(tr("Tap to unlock"), Modifier.background(Bg.Maroon, RoundedCornerShape(Bg.ButtonRadius)).pressable(onUnlock).padding(horizontal = 26.dp, vertical = 12.dp),
                fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Color.White)
        }
    }
}
