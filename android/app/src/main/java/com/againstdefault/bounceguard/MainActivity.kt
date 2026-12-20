package com.againstdefault.bounceguard

import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import android.app.KeyguardManager
import android.view.WindowManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.againstdefault.bounceguard.data.BounceGuardDatabase
import com.againstdefault.bounceguard.ui.LockedScreen
import com.againstdefault.bounceguard.ui.DataWipe
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.againstdefault.bounceguard.alerts.PromiseClip
import com.againstdefault.bounceguard.data.MoneyRepository
import com.againstdefault.bounceguard.ui.BounceGuardApp
import javax.inject.Inject
import com.againstdefault.bounceguard.ui.theme.BounceGuardTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {
    @Inject lateinit var db: BounceGuardDatabase
    private val prefs by lazy { getSharedPreferences("bg_state", MODE_PRIVATE) }
    /** App lock (spec 16.1): on by default; fingerprint or the phone's PIN. */
    private val lockOn = mutableStateOf(true)
    private val unlocked = mutableStateOf(false)
    private var leftAt = 0L
    private fun deviceSecure() = getSystemService(KeyguardManager::class.java).isDeviceSecure
    private fun authenticate(then: () -> Unit) {
        val authenticators = if (Build.VERSION.SDK_INT >= 30) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(com.againstdefault.bounceguard.ui.i18n.tr("Unlock BounceGuard")).setSubtitle(com.againstdefault.bounceguard.ui.i18n.tr("Fingerprint or phone PIN"))
            .setAllowedAuthenticators(authenticators).apply { if (Build.VERSION.SDK_INT < 30) setNegativeButtonText(com.againstdefault.bounceguard.ui.i18n.tr("Cancel")) }.build()
        BiometricPrompt(this, ContextCompat.getMainExecutor(this), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = then()
        }).authenticate(info)
    }
    private fun unlock() = authenticate { unlocked.value = true }
    /** Turning the lock off needs the fingerprint or PIN first. */
    private fun setLock(on: Boolean) {
        if (on) { lockOn.value = true; prefs.edit().putBoolean("appLock", true).apply() }
        else authenticate { lockOn.value = false; prefs.edit().putBoolean("appLock", false).apply() }
    }
    override fun onStart() { super.onStart(); if (System.currentTimeMillis() - leftAt > 60_000) unlocked.value = false }
    override fun onStop() { super.onStop(); leftAt = System.currentTimeMillis() }

    /** A screen to open from a notification ("fix"). */
    private val openScreen = mutableStateOf<String?>(null)
    @Inject lateinit var repo: MoneyRepository
    /** After the user answers, check again so a notice held back for lack of permission can show. */
    private val notifications = registerForActivityResult(ActivityResultContracts.RequestPermission()) { repo.refresh() }
    private val mic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) PromiseClip.start(this) else Toast.makeText(this, "The microphone is needed to record your promise.", Toast.LENGTH_LONG).show()
    }
    private fun recordPromise() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) PromiseClip.start(this)
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        openScreen.value = intent?.getStringExtra("screen")
        lockOn.value = prefs.getBoolean("appLock", true)
        // colour style: saved choice, or a developer/demo switch ("palette" extra: emerald | violet | dark)
        val stylePrefs = getSharedPreferences("bg_state", MODE_PRIVATE)
        intent?.getStringExtra("palette")?.let { stylePrefs.edit().putString("palette", it).apply() }
        com.againstdefault.bounceguard.ui.theme.Bg.p = com.againstdefault.bounceguard.ui.theme.Palettes.byId(stylePrefs.getString("palette", null))
        // the dark style needs light status-bar and navigation-bar icons
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            val light = !com.againstdefault.bounceguard.ui.theme.Bg.p.dark
            isAppearanceLightStatusBars = light; isAppearanceLightNavigationBars = light
        }
        setContent {
            BounceGuardTheme {
                val demo by repo.demoMode.collectAsState()
                @Suppress("UNUSED_VARIABLE") val pv by repo.profileStore.version.collectAsState()
                // FLAG_SECURE on money screens, off in demo mode so the video can be recorded (spec 16.1)
                LaunchedEffect(demo) { if (demo) window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) else window.addFlags(WindowManager.LayoutParams.FLAG_SECURE) }
                // the lock skips demo mode (sample data only) and phones with no screen lock set
                val needLock = lockOn.value && !unlocked.value && !demo && repo.profileStore.onboarded && deviceSecure()
                LaunchedEffect(needLock) { if (needLock) unlock() }
                if (needLock) { LockedScreen(::unlock); return@BounceGuardTheme }
                BounceGuardApp(
                    lockOn = lockOn.value, onLock = ::setLock, onDeleteAll = { DataWipe.wipe(this, db) },
                    openScreen = openScreen.value, onScreenOpened = { openScreen.value = null },
                    askNotifications = { if (Build.VERSION.SDK_INT >= 33) notifications.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    askMicThenRecord = ::recordPromise,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openScreen.value = intent.getStringExtra("screen")
    }
}
