package com.againstdefault.bounceguard.ui

import com.againstdefault.bounceguard.ui.i18n.tr

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.againstdefault.bounceguard.ui.components.AccentGradient
import com.againstdefault.bounceguard.ui.components.BgIcon
import com.againstdefault.bounceguard.ui.components.pressable
import com.againstdefault.bounceguard.ui.theme.Bg
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.againstdefault.bounceguard.BounceGuardApplication
import com.againstdefault.bounceguard.ui.components.BottomNav
import com.againstdefault.bounceguard.ui.components.Tab
import com.againstdefault.bounceguard.ui.components.TouchRing
import com.againstdefault.bounceguard.ui.theme.BgPage

enum class Screen { HOME, FORECAST, FIX, SETTINGS, ASK, BILLS, LOOK, UPCOMING, SUBS, HEALTH, METERS, HPLAN, GOALS, CHECKIN, PLAN, PLANRULES, PRIVACY, STATS, ADDBILL, PROFILE, AFTER_BOUNCE, WHAT_IF, CHECK_THESE, ACCURACY, TRANSACTIONS, ENVELOPES }

/** The four tab roots: the bottom bar shows only on these; every other screen has its own back button. */
private val TAB_ROOTS = setOf(Screen.HOME, Screen.BILLS, Screen.HEALTH, Screen.GOALS)

/** How much bigger all text is than the size written in each screen (user: "much bigger"; 13 sp → 15, 16 → 18, 30 → 35). */
const val TEXT_SCALE = 1.15f

/** App shell: page background, touch ring, screens with slide transitions, bottom navigation. */
@Composable
fun BounceGuardApp(lockOn: Boolean, onLock: (Boolean) -> Unit, onDeleteAll: () -> Unit, openScreen: String?, onScreenOpened: () -> Unit, askNotifications: () -> Unit, askMicThenRecord: () -> Unit, vm: AppViewModel = hiltViewModel()) {
    val d = androidx.compose.ui.platform.LocalDensity.current
    // one language for the whole app: the onboarding choice (Settings can change it); English until one is chosen
    val pv by vm.repository.profileStore.version.collectAsStateWithLifecycle()
    // reading pv here subscribes to every profile change, so a new language redraws every screen (key below)
    val lang = pv.let { (vm.repository.profileStore.get("language") as? String)?.takeIf { it in setOf("en", "te", "hi") } ?: "en" }
    com.againstdefault.bounceguard.ui.i18n.I18n.lang = lang
    androidx.compose.runtime.key(lang) {
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(d.density, d.fontScale * TEXT_SCALE)) {
            AppShell(lockOn, onLock, onDeleteAll, openScreen, onScreenOpened, askNotifications, askMicThenRecord, vm)
        }
    }
}

@Composable
private fun AppShell(lockOn: Boolean, onLock: (Boolean) -> Unit, onDeleteAll: () -> Unit, openScreen: String?, onScreenOpened: () -> Unit, askNotifications: () -> Unit, askMicThenRecord: () -> Unit, vm: AppViewModel) {
    val snap by vm.snapshot.collectAsStateWithLifecycle()
    val demo by vm.demoMode.collectAsStateWithLifecycle()
    val stack = remember { mutableStateListOf(Screen.HOME) }
    val ctx = LocalContext.current
    fun go(s: Screen) { if (stack.last() != s) stack.add(s) }
    fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    BackHandler(stack.size > 1) { back() }
    // long-press to ask, and Ask answers that open a screen ("what_if" → sliders); whatIfArgs pre-set the sliders
    var askPrefill by remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    var whatIfArgs by remember { androidx.compose.runtime.mutableStateOf(0 to 0L) }
    val askAbout: (String) -> Unit = { q -> askPrefill = q; go(Screen.ASK) }
    // Transactions "+": open Ask with "Spent ₹" in the typing field and the keyboard up (nothing is asked yet)
    var askStartLog by remember { androidx.compose.runtime.mutableStateOf(false) }
    /** Screens an answer can open: "what_if:<delayDays>:<surpriseRupees>", "plan", "health", "goals", "bounce", "fix", "forecast", "bills", "reminders". */
    fun openFromAsk(target: String) {
        val parts = target.split(":")
        when (parts[0]) {
            "what_if" -> { whatIfArgs = (parts.getOrNull(1)?.toIntOrNull() ?: 0) to (parts.getOrNull(2)?.toLongOrNull() ?: 0L); go(Screen.WHAT_IF) }
            "plan" -> go(Screen.PLAN); "reminders" -> go(Screen.PLANRULES); "fix" -> go(Screen.FIX); "forecast" -> go(Screen.FORECAST)
            "bounce" -> go(Screen.AFTER_BOUNCE); "checkin" -> go(Screen.CHECKIN)
            "health" -> { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.HEALTH) }
            "goals" -> { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.GOALS) }
            "bills" -> { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.BILLS) }
            "check_these" -> go(Screen.CHECK_THESE); "accuracy" -> go(Screen.ACCURACY)
            "transactions" -> go(Screen.TRANSACTIONS); "envelopes" -> go(Screen.ENVELOPES)
        }
    }
    LaunchedEffect(openScreen) { when (openScreen) { "fix" -> { go(Screen.FIX); onScreenOpened() }; "plan" -> { go(Screen.PLAN); onScreenOpened() }; "ask" -> { go(Screen.ASK); onScreenOpened() }; "health" -> { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.HEALTH); onScreenOpened() }
        "checkin" -> { go(Screen.CHECKIN); onScreenOpened() }
        // "ask:<question>" opens Ask with the question asked (developer test hook: adb am start --es screen "ask:…")
        else -> if (openScreen?.startsWith("ask:") == true) { askAbout(openScreen.removePrefix("ask:")); onScreenOpened() } } }
    // first run: Talk-to-Start (spec 9) before anything else
    @Suppress("UNUSED_VARIABLE") val pv by vm.repository.profileStore.version.collectAsStateWithLifecycle()
    if (!vm.repository.profileStore.onboarded) {
        com.againstdefault.bounceguard.onboarding.OnboardingFlow(vm.repository, vm.brain, snap) { askNotifications(); stack.clear(); stack.add(Screen.HOME) }
        return
    }

    androidx.compose.runtime.CompositionLocalProvider(com.againstdefault.bounceguard.ui.components.LocalAskAbout provides askAbout, com.againstdefault.bounceguard.ui.components.LocalOpen provides { t: String -> openFromAsk(t) }) {
    TouchRing {
        BgPage {
            AnimatedContent(stack.last(), transitionSpec = {
                val fwd = targetState.ordinal > initialState.ordinal
                (slideInHorizontally(tween(320)) { if (fwd) it / 4 else -it / 4 } + fadeIn(tween(320))) togetherWith
                    (slideOutHorizontally(tween(320)) { if (fwd) -it / 4 else it / 4 } + fadeOut(tween(200)))
            }, label = "screens") { screen ->
                // room for the bottom bar (with its hump) only where it shows, so nothing hides behind it
                Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = when (screen) { in TAB_ROOTS -> 140.dp; Screen.ASK -> 32.dp; else -> 96.dp })) {
                    val s = snap
                    when (screen) {
                        Screen.HOME -> HomeScreen(s, demo, onSettings = { go(Screen.SETTINGS) }, onFix = { go(Screen.FIX) }, onForecast = { go(Screen.FORECAST) },
                            onTryDemo = { askNotifications(); vm.enterDemo() }, onAllBills = { go(Screen.UPCOMING) }, onPlan = { go(Screen.PLAN) },
                            onAsk = { go(Screen.ASK) }, onAddBill = { go(Screen.ADDBILL) }, onInsights = { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.HEALTH) },
                            onWhatIf = { whatIfArgs = 0 to 0L; go(Screen.WHAT_IF) }, onBounce = { go(Screen.AFTER_BOUNCE) },
                            planLocked = s?.profile?.lockedPlan?.locked == true)
                        Screen.BILLS -> if (s != null && !s.isEmpty) BillsScreen(s, vm.answers, onLook = { go(Screen.LOOK) }, onUpcoming = { go(Screen.UPCOMING) }, onSubs = { go(Screen.SUBS) },
                            top = { YourMoneySection(s, vm.answers, onAdd = { go(Screen.ADDBILL) }, onProfile = { go(Screen.PROFILE) }) }, showDonut = false)
                            else NoData()
                        Screen.LOOK -> if (s != null && !s.isEmpty) NeedsLookScreen(s, vm.answers, ::back)
                        Screen.UPCOMING -> if (s != null && !s.isEmpty) UpcomingBillsScreen(s, vm.answers, ::back) { go(Screen.FIX) }
                        Screen.SUBS -> if (s != null && !s.isEmpty) SubscriptionsScreen(s, vm.answers, ::back)
                        Screen.HEALTH -> if (s != null && !s.isEmpty) MoneyAnalyticsScreen(s, s.profile.dependants ?: 0, { vm.answers.dependants = it }, { go(Screen.METERS) }, { go(Screen.HPLAN) },
                            onForecast = { go(Screen.FORECAST) }, onFix = { go(Screen.FIX) }, onBills = { go(Screen.UPCOMING) }) else NoData()
                        Screen.METERS -> if (s != null && !s.isEmpty) MetersScreen(s, ::back)
                        Screen.HPLAN -> if (s != null && !s.isEmpty) HealthPlanScreen(s, ::back)
                        Screen.GOALS -> if (s != null && !s.isEmpty) GoalsScreen(s, vm.answers, top = { MoneyProfileCard(s) { go(Screen.PROFILE) } }) { go(Screen.CHECKIN) } else NoData()
                        Screen.ADDBILL -> if (s != null && !s.isEmpty) AddBillScreen(s, vm.answers, ::back) else NoData()
                        Screen.PROFILE -> if (s != null && !s.isEmpty) MoneyProfileScreen(s, vm.answers, ::back,
                            onGoals = { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.GOALS) }, onPlan = { go(Screen.PLAN) }) else NoData()
                        Screen.CHECKIN -> if (s != null && !s.isEmpty) CheckinScreen(s, vm.answers, ::back)
                        Screen.PLAN -> if (s != null && !s.isEmpty) SalaryPlanScreen(s, vm.answers, ::back, { go(Screen.PLANRULES) }) { go(Screen.FIX) }
                        Screen.PLANRULES -> if (s != null && !s.isEmpty) SalaryRulesScreen(s, vm.answers, ::back) { text ->
                            (ctx.applicationContext as BounceGuardApplication).alertWatcher.scheduleRule(text, System.currentTimeMillis() + 10_000)
                            Toast.makeText(ctx, tr("The reminder rings in 10 seconds."), Toast.LENGTH_SHORT).show()
                        }
                        Screen.FORECAST -> if (s != null && !s.isEmpty) ForecastScreen(s, ::back) { go(Screen.FIX) }
                        Screen.FIX -> if (s != null && !s.isEmpty) FixScreen(s, vm.fixState, ::back) {
                            (ctx.applicationContext as BounceGuardApplication).alertWatcher.remindTonight()
                        }
                        Screen.SETTINGS -> SettingsScreen(s, demo, vm.fixState, ::back,
                            onDemo = { on -> if (on) { askNotifications(); vm.enterDemo() } else vm.exitDemo() },
                            onFastForward = { vm.fastForward(); Toast.makeText(ctx, tr("Now Wed 3 Feb, 7 pm"), Toast.LENGTH_SHORT).show() },
                            onRecord = askMicThenRecord, onPrivacy = { go(Screen.PRIVACY) }, onStats = { go(Screen.STATS) },
                            lang = com.againstdefault.bounceguard.ui.i18n.I18n.lang, onLanguage = { vm.repository.profileStore.set("language", it) })
                        Screen.PRIVACY -> PrivacyScreen(lockOn, onLock, ::back, onDeleteAll)
                        Screen.STATS -> StatsScreen(vm.brain, ::back)
                        Screen.ASK -> com.againstdefault.bounceguard.ask.AskScreen(s?.takeIf { !it.isEmpty }, vm.brain, ::back, prefill = askPrefill.also { askPrefill = null }, onOpen = ::openFromAsk,
                            startLog = askStartLog.also { askStartLog = false })
                        Screen.TRANSACTIONS -> if (s != null && !s.isEmpty) TransactionsScreen(s, ::back, onAdd = { askStartLog = true; go(Screen.ASK) }) else NoData()
                        Screen.ENVELOPES -> if (s != null && !s.isEmpty) EnvelopesScreen(s, ::back) else NoData()
                        Screen.CHECK_THESE -> if (s != null) CheckTheseScreen(s, ::back) else NoData()
                        Screen.ACCURACY -> AccuracyScreen(s, ::back)
                        Screen.AFTER_BOUNCE -> if (s != null && !s.isEmpty) AfterBounceScreen(s, vm.answers, ::back) else NoData()
                        Screen.WHAT_IF -> if (s != null && !s.isEmpty) WhatIfScreen(s, ::back, { go(Screen.FIX) }, whatIfArgs.first, whatIfArgs.second) else NoData()
                    }
                }
            }
            if (stack.last() in TAB_ROOTS) Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.BottomCenter) {
                val active = when {
                    stack.last() == Screen.HOME -> Tab.HOME
                    stack.any { it in setOf(Screen.HEALTH, Screen.METERS, Screen.HPLAN) } -> Tab.HEALTH
                    stack.any { it in setOf(Screen.GOALS, Screen.CHECKIN, Screen.PROFILE) } -> Tab.GOALS
                    stack.any { it in setOf(Screen.BILLS, Screen.LOOK, Screen.UPCOMING, Screen.SUBS, Screen.ADDBILL) } -> Tab.BILLS
                    else -> Tab.HOME
                }
                BottomNav(active, onTab = { t ->
                    when (t) {
                        Tab.HOME -> { stack.clear(); stack.add(Screen.HOME) }
                        Tab.BILLS -> { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.BILLS) }
                        Tab.HEALTH -> { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.HEALTH) }
                        Tab.GOALS -> { stack.clear(); stack.add(Screen.HOME); stack.add(Screen.GOALS) }
                        else -> Toast.makeText(ctx, tr("{0} comes in a later build step.", t.label), Toast.LENGTH_SHORT).show()
                    }
                }, onMic = { go(Screen.ASK) })
            } else if (stack.last() != Screen.ASK) Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.BottomEnd) {
                // every other screen: a small mic orb, so Ask is one tap away everywhere
                val askLabel = tr("Ask")
                Box(Modifier.size(56.dp).shadow(12.dp, CircleShape, ambientColor = Bg.Accent.copy(alpha = 0.40f), spotColor = Bg.Accent.copy(alpha = 0.40f))
                    .background(AccentGradient, CircleShape).semantics { contentDescription = askLabel }.pressable({ go(Screen.ASK) }),
                    contentAlignment = Alignment.Center) { BgIcon("mic", Color.White, 24.dp, 2f) }
            }
        }
    }
    }
}

@Composable
private fun NoData() = androidx.compose.material3.Text(tr("Turn on demo mode in Settings (top right on Home) to see this."),
    fontFamily = com.againstdefault.bounceguard.ui.theme.Poppins, color = com.againstdefault.bounceguard.ui.theme.Bg.Ink)
