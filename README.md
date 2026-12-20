<div align="center">

# BounceGuard

### Know before you spend.

**An offline money coach for India.** It reads your bank SMS, forecasts every account 35 days ahead,
warns you *before* an EMI bounces, and answers money questions by voice in **Telugu, Hindi and English**.
All of this runs on the phone: the app has **no internet permission**.

**Team Against Default** · iQOO Builders Cup 2026 · FinTech track

[**▶ Watch the demo video**](https://github.com/ravivarmakompally9/bounceguard/releases/latest) ·
[**⬇ Download the APK**](https://github.com/ravivarmakompally9/bounceguard/releases/latest) ·
[How it works](#how-it-works) · [Accuracy](#money-brain-our-own-on-device-ai)

<img src="docs/screenshots/still_home.png" width="200" alt="Home: free to spend ₹6,300"/>
<img src="docs/screenshots/still_ask_te_answer.png" width="200" alt="Asked in Telugu: not now, with a safe date"/>
<img src="docs/screenshots/still_forecast_safe.png" width="200" alt="35-day forecast after Simulate rescue"/>
<img src="docs/screenshots/still_offline_answer.png" width="200" alt="Answering in airplane mode"/>

</div>

---

## The problem

Money in India now moves in tiny, scattered taps, and nobody adds it up.

| | | Source |
|---|---|---|
| **~82 crore** | UPI payments every day (2,471 crore in Nov 2026) | NPCI UPI statistics |
| **86%** | of shop (P2M) UPI payments are under ₹500 | NPCI data via PIB, FY2026 |
| **3 in 4** | UPI users say they spend more since using UPI | IIIT Delhi study, 276 people, 2024 |
| **80%** | of employees run out of salary before month-end | EY–Refyne survey, 2021 |
| **~1 in 4** | auto-debit (NACH) attempts come back unpaid | NPCI NACH data, Nov 2026: 5.0 of 19.7 crore |
| **₹590** | a typical bank bounce charge (₹500 + GST), plus the lender's fee and a credit mark | bank schedules |

Most money apps look **backwards**: they tell you what you already spent. Your bank tells you **after** an EMI
bounces. Many tools also want your financial data on their servers, and almost none speak Telugu or Hindi.
Full source list: [`docs/problem-research-sources.md`](docs/problem-research-sources.md).

## What BounceGuard does

| Real problem | What the app does |
|---|---|
| *"Where did my money go?"* Spending is scattered across apps, banks and cash | **Talk-to-Start** setup reads 90 days of bank SMS **on the phone**, finds accounts, salary, EMIs and bills, and shows one number: **free to spend today**. Insights show where it went (e.g. 123% of your usual). |
| *"Can I afford this?"* | **Can I Spend This?** Ask in Telugu, Hindi or English. The app checks every bill ahead and answers yes/no **with a safe date**. A What-if slider shows the trade-off live. |
| *"Will my EMI bounce?"* Money is in the wrong account on the wrong day | **EMI Guard** projects every account 35 days ahead, flags the shortfall (bill + safety buffer − projected balance), and shows the exact fix (*move ₹2,350 SBI → ICICI by Thu 6 pm*). Two days before, if it's still not fixed, **your phone rings** with a full-screen call in your language. After a bounce, it shows the real cost and the next steps. |
| *"Salary runs out by the 20th"* | **Salary Plan** gives every rupee a job (EMIs, rent, bills, goals, buffer, free). **Money Health** checks you against healthy targets for your age. |
| *"I never stick to goals"* | **Goals Coach**: Goa by June, ₹4,500 a month, weekly check-ins, streaks, and a coach that motivates (*"No excuses: ₹1,050 a week gets you back"*). |
| *"I just want a glance"* | A **home-screen widget**: free to spend, the next risk with its fix, and a one-tap mic. |

## How it works

```mermaid
flowchart LR
  SMS["Bank SMS / UPI alerts"] --> P["On-device SMS parser<br/>(regex + Money Brain fallback)"]
  P --> L["Encrypted ledger<br/>Room + SQLCipher"]
  L --> F["35-day forecast engine"]
  V["Your voice<br/>(Telugu / Hindi / English)"] --> STT["IndicConformer speech-to-text<br/>(ONNX, on device)"]
  STT --> MB["Money Brain<br/>fine-tuned FunctionGemma 270M<br/>(LiteRT-LM)"]
  MB -->|"picks 1 of 17 actions"| CG["CallGuard<br/>(sanity check)"]
  CG --> E["Deterministic engine<br/>computes every rupee"]
  F --> E
  E --> A["Answer card + voice<br/>(Piper Telugu/Hindi, Android TTS)"]
```

**The AI never makes up a number.** Money Brain only decides *what you mean* (which of 17 actions, plus its
arguments). A Kotlin engine computes every rupee and date from your ledger. Answers come from templates in
3 languages × 3 tones.

## Money Brain: our own on-device AI

Google's **FunctionGemma 270M**, fine-tuned by us with LoRA on **2,301 training examples we wrote** (spoken
Telugu / Hindi / English, code-mixed "Tenglish" and "Hinglish", and messy bank SMS), exported to **LiteRT-LM**,
and bundled in the app.

| Model | Right action | Right amount |
|---|---|---|
| FunctionGemma 270M, untrained | 2.5% | 5.1% |
| **Money Brain (fine-tuned, round 3, shipped)** | **94.5%** | **97.7%** |

Scored on a frozen **363-question test set** (held-out phrasings + 2 unseen bank SMS formats) with the same
LiteRT-LM engine as the phone. By language: Telugu 96.2%, Hindi 96.2%, English 100%, SMS 100%,
Tenglish 92.3%, Hinglish 76.9%. Replies take about 3–5 s on a Moto G45. **Proven offline:** filmed answering in
airplane mode (see the demo video).

The 17 actions: `set_profile, add_goal, health_status, explain, check_bill, list_bills, bounce_status,
free_to_spend, check_spend, what_if, log_cash, salary_plan, add_reminder, goal_status, record_transaction,
coach, clarify`.

## Privacy by design

- **No `INTERNET` permission** in the manifest. Your money data physically cannot leave the phone.
- Raw SMS text is never stored; promotional senders are dropped (TRAI suffixes); OTP messages are ignored.
- The ledger is encrypted with **SQLCipher**, with the key in the Android **Keystore**; an optional app lock uses fingerprint or PIN.
- "Delete all data" in Settings.

## Try it

1. Download `BounceGuard.apk` from the [latest release](https://github.com/ravivarmakompally9/bounceguard/releases/latest)
   (≈720 MB: the AI and voice models are inside, which is why it works offline).
2. Allow "Install unknown apps" for your browser or file manager, then install it. Android 9+, 64-bit ARM phones.
3. On first open, choose **"Use the sample SMS (demo)"** to load the demo persona (Ravi: ICICI + SBI, a bike EMI,
   rent, a Goa goal). Settings → Demo mode → **Fast-forward** shows the ringing EMI call.
4. Try the mic with questions from [`docs/Demo questions 20 Dec.md`](docs/Demo%20questions%2020%20Dec.md).

## Build from source

```bash
cd android
./gradlew :core:engine:test :core:sms:test :app:testDebugUnitTest   # unit tests
./gradlew :app:assembleDebug
```

The model files are too large for git (`assets/brain/*.litertlm`, `assets/voice/stt-*`, `tts-*`). Either copy
them from the released APK (`unzip BounceGuard.apk 'assets/*' -d android/app/src/main/`) or rebuild Money Brain
with the scripts in [`model/train`](model/train) (`make_dataset.py` → `finetune.py` → `convert.py` →
`eval_litert.py`).

## Tech stack

Kotlin · Jetpack Compose + Material 3 · Hilt · Coroutines/Flow · Room + **SQLCipher** · WorkManager + exact alarms ·
**LiteRT-LM** (FunctionGemma 270M) · **sherpa-onnx** (IndicConformer STT, Piper TTS) · Glance widget ·
CallStyle full-screen notifications · BiometricPrompt. Training: Python, Hugging Face Transformers, TRL, PEFT (LoRA).

## Repository layout

```
android/        the app (Kotlin): app UI, core/engine (forecast, spend check, salary plan, CallGuard …),
                core/sms (SMS reader & parser), core/data (encrypted ledger)
model/train/    dataset generation, LoRA fine-tuning, LiteRT conversion, evaluation, all results (results/*.json)
model/voice/    speech-to-text benchmarks, language ID, voice tests
docs/           how we built and present it, specs, demo questions, problem research sources, screenshots
```

## Honest limits

- A hackathon prototype built in about three days; demo data is a sample persona, not a real bank account.
- English spoken replies use the phone's built-in offline voice; Telugu and Hindi use bundled Piper voices.
- The English mic uses Android's recognizer with "prefer offline". The Telugu/Hindi mic runs fully on device.
- Not financial advice, and the app never moves money; it tells you what to do.

## Team

**Team Against Default**: iQOO Builders Cup 2026, FinTech & Commerce track.

Fonts: Poppins and Playfair Display (SIL Open Font License, see `OFL-*.txt`). Narration in the demo video:
ElevenLabs voice "Yashraj".
