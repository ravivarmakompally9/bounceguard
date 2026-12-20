package com.againstdefault.bounceguard.alerts

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.speech.tts.TextToSpeech
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.engine.Money
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.MaroonGradient
import com.againstdefault.bounceguard.ui.components.PrimaryButton
import com.againstdefault.bounceguard.ui.components.Segmented
import com.againstdefault.bounceguard.ui.components.TouchRing
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.theme.Bg
import com.againstdefault.bounceguard.ui.theme.BgPage
import com.againstdefault.bounceguard.ui.theme.BounceGuardTheme
import com.againstdefault.bounceguard.ui.theme.Playfair
import com.againstdefault.bounceguard.ui.theme.Poppins
import com.againstdefault.bounceguard.ui.Fmt
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.delay
import java.util.Locale
import javax.inject.Inject
import com.againstdefault.bounceguard.ui.i18n.tr

/** The full-screen "BounceGuard calling" screen (spec 11.3.5), shown over the lock screen. */
@AndroidEntryPoint
class CallActivity : ComponentActivity(), TextToSpeech.OnInitListener {
    @Inject lateinit var repo: MoneyRepository
    @Inject lateinit var fixState: FixState
    @Inject lateinit var watcher: AlertWatcher

    private var ringtone: Ringtone? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var pending: Pair<String, String>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))  // dark call screen: light bar icons
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        tts = TextToSpeech(this, this)
        startRinging()
        com.againstdefault.bounceguard.ui.i18n.I18n.lang = (repo.profileStore.get("language") as? String)?.takeIf { it in setOf("en", "te", "hi") } ?: "en"
        setContent {
            BounceGuardTheme {
                val snap by repo.snapshot.collectAsState()
                val s = snap ?: return@BounceGuardTheme
                val sf = s.forecast.shortfalls.firstOrNull()
                if (sf == null) { LaunchedEffect(Unit) { hangUp(); finish() }; BgPage { }; return@BounceGuardTheme }
                val fix = s.forecast.fix
                var lang by remember { mutableIntStateOf(AlertTexts.languages.indexOf(s.profile.language).coerceAtLeast(0)) }
                val line = AlertTexts.call(AlertTexts.languages[lang], s.profile, sf, fix)
                LaunchedEffect(lang) {
                    if (lang == AlertTexts.languages.indexOf(s.profile.language).coerceAtLeast(0)) delay(3500) // ring first
                    stopRinging()
                    if (!promisePlayed && PromiseClip.exists(this@CallActivity)) {
                        promisePlayed = true
                        clipPlayer = PromiseClip.play(this@CallActivity) { speak(AlertTexts.languages[lang], line) }
                    } else speak(AlertTexts.languages[lang], line)
                }
                // same bigger text as the rest of the app (TEXT_SCALE, set at the app shell's root)
                val d = androidx.compose.ui.platform.LocalDensity.current
                androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * com.againstdefault.bounceguard.ui.TEXT_SCALE)) {
                TouchRing {
                    CallScreen(
                        subtitle = tr("{0} · {1} {2} short · {3}", sf.bill.name, sf.account.bank, Money.format(sf.amount), Fmt.dayShort(sf.due)),
                        promiseSeconds = if (PromiseClip.exists(this@CallActivity)) PromiseClip.seconds(this@CallActivity) else null,
                        lang = lang, onLang = { lang = it }, line = line,
                        shareLine = AlertTexts.share(AlertTexts.languages[lang], sf, fix),
                        // spec 20: bank app missing → hide the button
                        showBank = BankApps.isInstalled(this@CallActivity, fix?.from?.bank ?: sf.account.bank),
                        onBank = { hangUp(); BankApps.open(this@CallActivity, fix?.from?.bank ?: sf.account.bank) },
                        onAfterSalary = { fixState.set(sf, FixState.Action.NOT_NEEDED, System.currentTimeMillis()); watcher.remindAfterSalary(); hangUp(); finish() },
                        onShare = { text -> hangUp(); startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null)) },
                        onGotIt = { hangUp(); finish() },
                    )
                }
                }
            }
        }
    }

    private fun startRinging() {
        runCatching {
            ringtone = RingtoneManager.getRingtone(this, RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE))?.apply {
                audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE).build()
                play()
            }
            getSystemService(Vibrator::class.java)?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 500, 600, 500, 600), -1))
        }
    }

    private fun stopRinging() { ringtone?.stop(); getSystemService(Vibrator::class.java)?.cancel() }

    override fun onInit(status: Int) {
        ttsReady = status == TextToSpeech.SUCCESS
        pending?.let { (l, t) -> speak(l, t) }
    }

    private var player: android.media.MediaPlayer? = null
    private var clipPlayer: android.media.MediaPlayer? = null
    private var promisePlayed = false

    /**
     * Speak the alert: TextToSpeech writes a WAV in app storage, then we play it ourselves
     * (newer Android can mute speech played by the background voice service).
     */
    private fun speak(lang: String, text: String) {
        // Telugu and Hindi: our own offline voices; English: the phone's offline en-IN voice
        if (com.againstdefault.bounceguard.voice.IndicVoice.supports(lang)) {
            player?.release(); player = null
            val id = ++callStream
            Thread {
                val ok = com.againstdefault.bounceguard.voice.IndicVoice.stream(this, lang, text, AudioAttributes.USAGE_ALARM) { isFinishing || callStream != id }
                if (!ok) runOnUiThread { if (!isFinishing) noVoice() }
            }.start()
            return
        }
        val t = tts
        if (t == null || !ttsReady) { pending = lang to text; return }
        val loc = when (lang) { "te" -> Locale("te", "IN"); "hi" -> Locale("hi", "IN"); else -> Locale("en", "IN") }
        // offline voices only: the app must work in airplane mode
        val voice = t.voices?.filter { it.locale.language == loc.language && !it.isNetworkConnectionRequired &&
            !it.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED) }?.maxByOrNull { it.quality }
        if (voice == null) { noVoice(); return }
        t.voice = voice
        player?.release(); player = null
        val file = java.io.File(cacheDir, "call_$lang.wav")
        t.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(id: String?) {}
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { runOnUiThread { noVoice() } }
            override fun onDone(id: String?) {
                runOnUiThread {
                    if (isFinishing) return@runOnUiThread
                    player = android.media.MediaPlayer().apply {
                        setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                        setDataSource(file.absolutePath); prepare(); start()
                    }
                }
            }
        })
        t.synthesizeToFile(com.againstdefault.bounceguard.engine.SpeechText.forSpeech(lang, text), null, file, "call_$lang")
    }

    @Volatile private var callStream = 0

    private fun noVoice() =
        Toast.makeText(this, tr("No offline voice for this language on this phone yet. The message is on screen."), Toast.LENGTH_LONG).show()

    private fun hangUp() { callStream++; stopRinging(); tts?.stop(); runCatching { player?.stop(); clipPlayer?.stop() }; Notifier.cancelCall(this) }

    override fun onDestroy() { hangUp(); player?.release(); clipPlayer?.release(); tts?.shutdown(); super.onDestroy() }
}

/** Opens the user's bank app if it is installed (packages are listed in the manifest's <queries>). */
object BankApps {
    private val PACKAGES = mapOf("SBI" to "com.sbi.lotusintouch", "ICICI" to "com.csam.icici.bank.imobile", "HDFC" to "com.snapwork.hdfc", "Axis" to "com.axis.mobile", "Kotak" to "com.msf.kbank.mobile")
    fun isInstalled(context: Context, bank: String) = PACKAGES[bank]?.let { context.packageManager.getLaunchIntentForPackage(it) } != null

    fun open(context: Context, bank: String) {
        val intent = PACKAGES[bank]?.let { context.packageManager.getLaunchIntentForPackage(it) }
        if (intent != null) context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        else Toast.makeText(context, tr("The {0} app isn't on this phone. Open your bank app to move the money.", bank), Toast.LENGTH_LONG).show()
    }
}

@Composable
private fun CallScreen(
    subtitle: String, promiseSeconds: Int?, lang: Int, onLang: (Int) -> Unit, line: String, shareLine: String,
    showBank: Boolean, onBank: () -> Unit, onAfterSalary: () -> Unit, onShare: (String) -> Unit, onGotIt: () -> Unit,
) {
    val pulse = rememberInfiniteTransition(label = "orb")
    val r by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(2400), RepeatMode.Restart), label = "ring")
    Box(Modifier.fillMaxSize().background(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(Bg.Ink, Bg.Ink, Bg.Ink)))) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 20.dp, vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(tr("INCOMING · LOCAL CALL"), Modifier.background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                fontFamily = Poppins, fontWeight = FontWeight.Bold, fontSize = 14.sp, letterSpacing = 1.4.sp, color = Bg.Accent)
            Spacer(Modifier.height(22.dp))
            Box(Modifier.size(110.dp).drawBehind {
                drawCircle(Bg.Accent.copy(alpha = 0.55f), size.minDimension / 2, style = Stroke(2.dp.toPx()))
                drawCircle(Bg.Accent.copy(alpha = 0.35f * (1 - r)), size.minDimension / 2 * (0.7f + 0.6f * r), style = Stroke(3.dp.toPx()))
            }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(76.dp).shadow(14.dp, CircleShape, spotColor = Bg.Accent.copy(alpha = 0.53f)).background(com.againstdefault.bounceguard.ui.components.AccentGradient, CircleShape), contentAlignment = Alignment.Center) {
                    BgIcon("shield", Color.White, 34.dp)
                }
            }
            Spacer(Modifier.height(14.dp))
            Text("BounceGuard", fontFamily = Playfair, fontWeight = FontWeight.Bold, fontSize = 32.sp, color = Color.White)
            Text(subtitle, fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, color = Bg.Accent, textAlign = TextAlign.Center)
            if (promiseSeconds != null) {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(10, 18, 13, 20, 9).forEachIndexed { i, h ->
                            val k by pulse.animateFloat(0.45f, 1f, infiniteRepeatable(tween(500 + i * 90), RepeatMode.Reverse), label = "w$i")
                            Box(Modifier.size(3.dp, (h * k).dp).background(Bg.Accent, RoundedCornerShape(2.dp)))
                        }
                    }
                    Text(tr("Your promise plays first · {0}", "0:%02d".format(promiseSeconds)), fontFamily = Poppins, fontSize = 16.sp, color = Color.White.copy(alpha = 0.8f))
                }
            }
            Spacer(Modifier.height(18.dp))
            Segmented(AlertTexts.languageNames, lang, onLang, Modifier.border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(18.dp)))
            Spacer(Modifier.height(16.dp))
            Text(line, Modifier.fillMaxWidth().background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(22.dp))
                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(22.dp)).padding(18.dp),
                fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 30.sp, color = Color.White)
            Spacer(Modifier.height(12.dp))
            Text(tr("BounceGuard never asks for your OTP or PIN."), fontFamily = Poppins, fontSize = 16.sp, color = Color.White.copy(alpha = 0.6f), textAlign = TextAlign.Center)
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                @Composable fun tile(icon: String, label: String, click: () -> Unit) = Column(
                    Modifier.weight(1f).background(Color.White.copy(alpha = 0.08f), RoundedCornerShape(20.dp)).border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(20.dp)).pressable(click).padding(vertical = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    BgIcon(icon, Bg.Accent, 22.dp)
                    Text(label, fontFamily = Poppins, fontWeight = FontWeight.Medium, fontSize = 15.sp, color = Color.White, maxLines = 1)
                }
                if (showBank) tile("bank", tr("Open bank app"), onBank)
                tile("clock", tr("After salary"), onAfterSalary)
                tile("share", tr("Share")) { onShare(shareLine) }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(56.dp).background(Bg.Accent, RoundedCornerShape(Bg.ButtonRadius)).pressable(onGotIt), contentAlignment = Alignment.Center) {
                Text(tr("Got it"), fontFamily = Poppins, fontWeight = FontWeight.SemiBold, fontSize = 18.sp, color = Color.White)
            }
        }
    }
}
