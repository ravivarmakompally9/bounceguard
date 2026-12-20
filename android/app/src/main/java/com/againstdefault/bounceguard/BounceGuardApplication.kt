package com.againstdefault.bounceguard

import android.app.Application
import com.againstdefault.bounceguard.alerts.AlertWatcher
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.launch

@HiltAndroidApp
class BounceGuardApplication : Application() {
    @Inject lateinit var alertWatcher: AlertWatcher
    @Inject lateinit var brain: com.againstdefault.bounceguard.brain.MoneyBrain
    @Inject lateinit var smsBrainReader: com.againstdefault.bounceguard.sms.SmsBrainReader
    override fun onCreate() {
        super.onCreate()
        // the colour style applies to every screen, including the call screen and notifications started without MainActivity
        com.againstdefault.bounceguard.ui.theme.Bg.p = com.againstdefault.bounceguard.ui.theme.Palettes.byId(getSharedPreferences("bg_state", MODE_PRIVATE).getString("palette", null))
        alertWatcher.start()
        smsBrainReader.start() // bank SMS the rules can't read → Money Brain → "Check these"
        // load the Money Brain in the background so the first question is fast
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { brain.load() }
    }
}
