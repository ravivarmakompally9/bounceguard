# Requirements check, 20 Dec 08:30 (code vs "BounceGuard build requirements.pdf")

Checked file by file in the code, not from memory. ✅ built · 🟡 partly · ❌ not built.

## Core
| Item | | Gap |
|---|---|---|
| SMS reader: 90 days + new SMS, TRAI filter, debit/credit/UPI/NACH/card/salary/bounce/mandate/loan closed/insurance, card spends separate, SMS text never stored | ✅ | Hindi covers debit/credit/balance only. BILLDESK*SPTFY not cleaned to "Spotify" |
| Unreadable SMS → Money Brain → "Check these" list | ❌ | Unread SMS are only marked "unknown" |
| Money Brain (our FunctionGemma, offline): 94.5% right action, 97.7% right amount | ✅ | — |
| Ask answers for check_spend, free_to_spend, check_bill, list_bills, bounce_status, goal_status, explain | ✅ | — |
| Ask answers for health_status, what_if, log_cash, salary_plan, add_reminder, coach, set_profile, add_goal, record_transaction | ❌ | They say "This action's screen comes in a later build step". **Visible in a demo** |
| Replies in 3 tones; tap-to-fix amount chips; 3 tappable options when unsure | 🟡 | 3 languages yes; tones only in the Sunday check-in; chips can't be tapped |
| Voice: listen → text → answer → speak, typing fallback, Telugu/Hindi/English auto-detect | ✅ | Mic only on the 4 main tabs, not every screen |
| 10-second promise clip played on the call | ✅ | — |

## The 6 features
| Feature | | Gaps |
|---|---|---|
| 1 Talk-to-Start | 🟡 | ✅ language, trust, permissions, scan, 6 questions, result screen. ❌ mic in onboarding chat is decoration only. ❌ manual entry when SMS is refused. ❌ uneven income (lowest of 3 months). 🟡 only rent can be confirmed |
| 2 Money Health Check | ✅ | 7 meters, bands, score, 3 things, Why?, trend, disclaimer. (Bands in code, not JSON; chart hand-drawn, not Vico) |
| 3 EMI Guard + Bills Hub | 🟡 | ✅ bill detection, Bills Hub, card bills, zombie mandate, Who charged me?, cancel guide, 35-day forecast, "Move ₹X by Thu 6 pm", Simulate rescue, triage, 3-day notice, 7 pm phone call with voice, quiet hours. 🟡 price hike / trial / still using: on screen only, no reminders. 🟡 call "Remind after salary" schedules nothing; Share sends text, not a card. ❌ **After-bounce screen** (retry watch, credit-report countdown, fee-reversal text). ❌ **Fix the cause** (timing mismatch, lender letter; drift found but not shown). Alarms lost after phone restart |
| 4 Can I Spend This? | 🟡 | ✅ free to spend on Home + widget, Yes / Yes but / Not now + safe date. ❌ **What-if sliders**. ❌ **Long-press to ask**. ❌ **Cash log** (understood, but nothing is recorded) |
| 5 Salary-Day Plan | 🟡 | ✅ pots on salary SMS, adjust + lock, if-then reminders fire. 🟡 fresh-start prompt only inside the Reminders screen |
| 6 Goals Coach | 🟡 | ✅ 3 goals + photo, monthly amount, monthly confirm, forgiving streak, celebration, check-in screen with voice and tones. ❌ Sunday 7 pm check-in is not scheduled (tap only). ❌ goal reminders |

## App-wide
| Item | | Gap |
|---|---|---|
| Demo mode, no INTERNET, privacy screen "0 bytes sent", encrypted DB, delete all, app lock, Stats panel, widget | ✅ | — |
| UPI notification reader (the mentor's "UPI under ₹500" question) | ❌ | Onboarding even says "later build step" |
| Accuracy check (50 real SMS; "warnings acted on · ₹ moved in time") | ❌ | — |
| Tech swaps | — | SharedPreferences instead of DataStore, MediaPlayer instead of ExoPlayer, no Coil, Canvas charts instead of Vico, no Robolectric/Compose UI tests. Works the same for the user |

## Mentor points (18 Dec)
Local only ✅ · voice onboarding ✅ · healthy zones by age ✅ · goals mentor ✅ · 5–6 features ✅ · UPI under ₹500 ❌ (reader not built)

## Update 08:50, after the build
Now built: all Ask actions (no "later build step" left), with a coaching line in each answer · After-bounce screen with fix-the-cause · What-if sliders · Long-press to ask · Cash log · UPI notification reader.
Checked on the phone: health, what-if, cash log, salary plan, reminder, coach answers. Not yet checked on the phone: the after-bounce screen, sliders, long-press, UPI reader.
Still not built: "Check these" list for unread SMS, manual entry when SMS is refused, uneven income, scheduled Sunday check-in, goal reminders, the accuracy-check screen.

## Update 09:10, round 2
Now also built: "Check these" + unread SMS → Money Brain · onboarding mic, manual entry, uneven income, editable salary/EMI · Sunday check-in, goal reminders, fresh-start prompts, trial/price-hike/still-using reminders, "Remind me after salary", reminders survive a restart · accuracy screen · merchant cleaning, more Hindi SMS, yearly cost by cycle, card-minimum warning.
Left: festivals are 2027 dates only; tap-to-fix amount chips still can't be tapped (Change re-asks instead); tech swaps (DataStore, Vico, ExoPlayer, Coil, Robolectric) unchanged.

## Update 13:20
Built since 09:10: Recent transactions, Spending envelopes, Today's tip on Home, Welcome screen; per-category spend answers; full redesign (Violet / Emerald / Dark styles, 3D images, 4-block Home, Insights polish); Money Brain guard (+45 on 2,244 spoken practice questions, 0 broken; test sets +1 / +2 / +2, 0 broken). All screens checked in Telugu and Hindi.
Still not built: festivals beyond 2027, tap-to-fix chips (Change re-asks instead), library swaps (DataStore, Vico, ExoPlayer, Coil, Robolectric).
In progress: Money Brain round 7 (needs the laptop charger).
