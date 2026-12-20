package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.alerts.FixState
import com.againstdefault.bounceguard.alerts.PromiseClip
import com.againstdefault.bounceguard.engine.Snapshot
import com.againstdefault.bounceguard.ui.components.BgCard
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.ScreenHeader
import com.againstdefault.bounceguard.ui.components.Switch
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.components.rise
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.Poppins

/** Settings: alert and call controls, and demo mode with fast-forward (spec 11.3.5, 15.2). */
@Composable
fun SettingsScreen(s: Snapshot?, demo: Boolean, fixState: FixState, onBack: () -> Unit, onDemo: (Boolean) -> Unit, onFastForward: () -> Unit, onRecord: () -> Unit, onPrivacy: () -> Unit = {}, onStats: () -> Unit = {},
                   lang: String = "en", onLanguage: (String) -> Unit = {}) {
    @Suppress("UNUSED_VARIABLE") val v by fixState.version.collectAsState()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val recording by PromiseClip.recording.collectAsState()
    @Suppress("UNUSED_VARIABLE") val cv by PromiseClip.version.collectAsState()
    val hasClip = PromiseClip.exists(ctx)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenHeader(tr("Settings"), tr("Alerts and demo"), onBack)
        // one language for the whole app (also chosen in onboarding)
        SectionLabel("APP LANGUAGE")
        Row(Modifier.fillMaxWidth().rise(10), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("en" to "English", "te" to "తెలుగు", "hi" to "हिंदी").forEach { (code, name) ->
                val on = code == lang
                Box(Modifier.weight(1f).height(56.dp).background(if (on) Bg.Accent else Bg.White, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .border(1.dp, if (on) Bg.Accent else Bg.Line, androidx.compose.foundation.shape.RoundedCornerShape(18.dp)).pressable({ onLanguage(code) }),
                    contentAlignment = Alignment.Center) {
                    Text(name, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = if (on) androidx.compose.ui.graphics.Color.White else Bg.Ink)
                }
            }
        }
        // colour style (20 Dec): three famous fintech looks; switching re-colours every screen
        SectionLabel("APP STYLE")
        Row(Modifier.fillMaxWidth().rise(15), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            com.againstdefault.bounceguard.ui.theme.Palettes.ALL.forEach { pal ->
                val on = pal.id == Bg.p.id
                Column(Modifier.weight(1f).background(Bg.White, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .border(if (on) 2.dp else 1.dp, if (on) Bg.Accent else Bg.Line, androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
                    .pressable({
                        ctx.getSharedPreferences("bg_state", android.content.Context.MODE_PRIVATE).edit().putString("palette", pal.id).apply()
                        (ctx as? android.app.Activity)?.recreate()
                    }).padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(34.dp).background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(pal.heroA, pal.heroB, pal.heroC)), androidx.compose.foundation.shape.CircleShape))
                    Text(tr(when (pal.id) { "emerald" -> "Emerald"; "violet" -> "Violet"; else -> "Dark" }), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, color = Bg.Ink)
                }
            }
        }
        SectionLabel("VOICE")
        BgCard(Modifier.rise(20), padding = 14.dp) {
            Row1("mic", Bg.TilePeach, Bg.Ink, tr("Your promise clip"),
                when { recording -> tr("Recording… speak now (10 seconds)"); hasClip -> "0:%02d".format(PromiseClip.seconds(ctx)); else -> null }) {
                Text(when { recording -> tr("Stop"); hasClip -> tr("Re-record"); else -> tr("Record") }, Modifier.pressable({ if (recording) PromiseClip.stop() else onRecord() }),
                    fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Maroon)
            }
        }
        SectionLabel("ALERTS AND CALLS")
        BgCard(Modifier.rise(40), padding = 14.dp) {
            Row1("phone", Bg.TileSky, Bg.Ink, tr("Ring me when an EMI is at risk"), null) { Switch(fixState.callsOn, { fixState.callsOn = !fixState.callsOn }, onColor = Bg.Accent) }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Bg.Line)
            Row1("moon", Bg.TileButter, Bg.Ink, tr("Quiet hours"), null) { Value(tr("9 pm–8 am")) }
            HorizontalDivider(Modifier.padding(vertical = 10.dp), color = Bg.Line)
            Row1("shield", Bg.TileMint, Bg.Ink, tr("Safety buffer"), null) { Value(Fmt.rs(s?.profile?.safetyBuffer ?: 50000)) }
        }
        // demo mode card (hero look, as in the frame)
        Column(
            Modifier.fillMaxWidth().rise(100).shadow(16.dp, RoundedCornerShape(Bg.HeroRadius), ambientColor = Bg.Ink.copy(alpha = 0.10f), spotColor = Bg.Ink.copy(alpha = 0.10f))
                .background(Bg.HeroBrush, RoundedCornerShape(Bg.HeroRadius)).border(1.dp, Color.White.copy(alpha = 0.70f), RoundedCornerShape(Bg.HeroRadius)).padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(36.dp).background(Color.White, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { BgIcon("play", Bg.AccentDeep, 16.dp) }
                Text(tr("Demo mode"), Modifier.weight(1f), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Bg.Ink)
                Switch(demo, { onDemo(!demo) }, onColor = Bg.Accent)
            }
            if (demo) {
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.60f), RoundedCornerShape(18.dp)).border(1.dp, Color.White.copy(alpha = 0.70f), RoundedCornerShape(18.dp))
                        .pressable(onFastForward).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(36.dp).background(Bg.Ink, CircleShape), contentAlignment = Alignment.Center) { BgIcon("clock", Color.White, 18.dp) }
                    Column(Modifier.weight(1f)) {
                        Text(tr("Fast-forward"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
                        Text(tr("To Wed 3 Feb, 7 pm · 2 days before the EMI"), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Soft)
                    }
                    BgIcon("chev", Bg.Muted, 18.dp)
                }
            }
        }
        // UPI app payment notifications (spec 9): status re-read when coming back from the phone's settings page
        var upiOn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(com.againstdefault.bounceguard.upi.UpiNotificationService.isGranted(ctx)) }
        // battery restriction (spec 27): status re-read on resume, like the UPI row
        var bgOn by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(runsInBackground(ctx)) }
        val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(lifecycle) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) { upiOn = com.againstdefault.bounceguard.upi.UpiNotificationService.isGranted(ctx); bgOn = runsInBackground(ctx) }
            }
            lifecycle.lifecycle.addObserver(obs); onDispose { lifecycle.lifecycle.removeObserver(obs) }
        }
        BgCard(Modifier.rise(120).pressable({ com.againstdefault.bounceguard.upi.UpiNotificationService.openSettings(ctx) }), padding = 14.dp) {
            Row1("wallet", Bg.TileMint, Bg.Ink, tr("Read UPI app payments"), null) { Switch(upiOn, { com.againstdefault.bounceguard.upi.UpiNotificationService.openSettings(ctx) }, onColor = Bg.Accent) }
        }
        BgCard(Modifier.rise(125).pressable({ askBackground(ctx) }), padding = 14.dp) {
            Row1("bell", Bg.TileButter, Bg.Ink, tr("Let alerts run in the background"), tr("So battery saver doesn't stop warnings")) { Value(if (bgOn) tr("On") else tr("Off")) }
        }
        BgCard(Modifier.rise(130).pressable(onPrivacy), padding = 14.dp) {
            Row1("lock", Bg.TileSky, Bg.Ink, tr("Privacy and app lock"), tr("0 bytes sent")) { BgIcon("chev", Bg.Muted, 18.dp) }
        }
        // Accuracy check (spec 9), next to the Stats entry below
        val openScreen = com.againstdefault.bounceguard.ui.components.LocalOpen.current
        BgCard(Modifier.rise(140).pressable({ openScreen("accuracy") }), padding = 14.dp) {
            Row1("chart", Bg.TileButter, Bg.Ink, tr("Accuracy check"), null) { BgIcon("chev", Bg.Muted, 18.dp) }
        }
        // hidden Stats screen: tap the version five times (spec 18)
        var taps by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
        Text(tr("BounceGuard {0} · offline", ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName), Modifier.fillMaxWidth().padding(vertical = 8.dp)
            .pressable({ taps++; if (taps >= 5) { taps = 0; onStats() } else if (taps >= 2) android.widget.Toast.makeText(ctx, tr("{0} more", 5 - taps), android.widget.Toast.LENGTH_SHORT).show() }),
            fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun SectionLabel(t: String) =
    Text(tr(t), fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.2.sp, color = Bg.Muted)

@Composable
private fun Value(t: String) = Text(t, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, color = Bg.Ink)

@Composable
private fun Row1(icon: String, tileBg: Color, tint: Color, title: String, sub: String?, trailing: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(40.dp).background(tileBg, RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { BgIcon(icon, tint, 20.dp) }
        Column(Modifier.weight(1f)) {
            Text(title, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Ink)
            if (sub != null) Text(sub, fontFamily = Poppins, fontSize = 14.sp, color = Bg.Muted)
        }
        trailing()
    }
}

/** True when the phone lets BounceGuard run in the background (not battery-optimised). */
private fun runsInBackground(ctx: android.content.Context): Boolean =
    (ctx.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager)?.isIgnoringBatteryOptimizations(ctx.packageName) == true

/** The phone's own "stop optimising battery?" prompt for this app; the general list if a phone doesn't have that prompt. */
@android.annotation.SuppressLint("BatteryLife")
private fun askBackground(ctx: android.content.Context) {
    runCatching {
        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:${ctx.packageName}")))
    }.recoverCatching { ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
}
