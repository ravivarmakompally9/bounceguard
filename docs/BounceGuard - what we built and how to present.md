# BounceGuard: what we built and how to present it

Team Against Default · iQOO Builders Cup 2026 · FinTech track

## 1. One sentence
**BounceGuard is a private money coach that lives on your phone.**
- It reads your bank SMS and forecasts every account.
- It warns you before a payment fails or before you overspend.
- You can just ask it, in Telugu, Hindi or English, "Can I spend this?"
- All of it runs offline, on the phone.

## 2. The problem (the hook)
- Auto-debits (EMIs, SIPs, subscriptions) bounce, and often the money was there, just in the wrong account.
- Each bounce costs about ₹1,300 in fees and can hit your credit report.
- Banks and apps like CRED remind you of due dates. **Nobody looks at your money before it's too late.**

## 3. What the app does (the 6 features)

| # | Feature | What the user gets |
|---|---|---|
| 1 | **Talk-to-Start** | A welcome screen, then a short voice/chat setup (6 questions). SMS fills in salary, rent and EMIs. If SMS is refused, manual entry works instead. |
| 2 | **Money Health Check** | A score out of 100 with 7 meters (EMIs, rent, savings, buffer, bills on time, insurance, investing), targets set for your age and family, "3 things to do this month", and a "Why?" on every meter. |
| 3 | **EMI Guard + Bills Hub** | Every bill found from SMS; a 35-day forecast per account; "Move ₹2,350 from SBI to ICICI by Thu 6 pm"; Simulate rescue; **the phone rings** 2 days before a shortfall; after a bounce: cost, retry date, credit-report countdown, a fee-reversal text and a letter to the lender. Also price hikes, free trials, "Who charged me?" and zombie mandates. |
| 4 | **Can I Spend This?** | Free to spend till salary (Home and widget); ask by voice for Yes / Yes, but / Not now plus the earliest safe date; What-if sliders; long-press anything to ask about it; cash and UPI payments counted. |
| 5 | **Salary-Day Plan** | Pots on salary day, adjust and lock, if-then reminders, fresh-start prompts. |
| 6 | **Goals Coach** | Up to 3 goals with a photo, the monthly amount needed, a forgiving streak, a Sunday 7 pm voice check-in in your tone, and a celebration. |

**Extras:** Recent transactions, spending envelopes, a "Check these" list for SMS we couldn't read, the UPI notification reader, an accuracy screen, a Stats panel, the privacy screen ("0 bytes sent"), app lock, demo mode, a home-screen widget, and 3 colour styles.

## 4. How it works (the flow)
```
Bank SMS ──► SMS reader (TRAI filter + regex) ──fails──► Money Brain (reads it) ──unsure──► "Check these"
UPI app notifications ──► UPI reader (no double count with SMS)
                 │
                 ▼
     Encrypted ledger on the phone (SQLCipher, key in Android Keystore)
                 │
                 ▼
  Kotlin engines: bills · 35-day forecast · free-to-spend · health · goals · salary plan
                 │                                   ▲
                 ▼                                   │ exact action
  Screens · widget · alerts · the phone ringing      │
                                                     │
Voice ──► listeners (Telugu + Hindi IndicConformer, phone's English) ──► pick the language
      ──► clean the words (numbers, bank names) ──► MONEY BRAIN (our model) ──► guard ──► engine numbers
      ──► answer in the same language, on screen and spoken (our Telugu/Hindi voices)
```
**The rule that makes it trustworthy:** the AI never computes a number. The model only decides *what* to do; the engines compute every rupee.

## 5. The AI: our own Money Brain
- **Model:** Google FunctionGemma 270M, **fine-tuned by us**, running on the phone with LiteRT-LM (int8, about 290 MB).
- **Its three jobs:** turn mixed Telugu, Hindi and English speech into one of 17 actions; read bank SMS the rules can't; choose the coach message.
- **Numbers to show:**

| Measure | Result |
|---|---|
| Right action, before → after our fine-tuning (363 held-out test questions) | **2.5% → 94.5%** |
| Right amount | **97.7%** |
| By language | Telugu 96%, Hindi 96%, English 100%, Tenglish 92%, Hinglish 77%, SMS 100% |
| Spoken questions (through the real listener) | about 80% right action |
| Guard layer on top (2,244 spoken practice questions) | 45 more answers right, 0 broken |

- **Voice:** IndicConformer listeners (Telugu and Hindi), a language picker that's 98% right on Telugu vs Hindi, and our offline Telugu and Hindi voices. The first spoken words come in about 0.5 s.
- **Safety:** every write needs a Yes; amounts come from your words, never invented; unclear questions get 3 tap options.

## 6. Demo script (about 2½ minutes)
Use **demo mode** (Settings) and English for the main run; switch languages only where noted.

1. **Hook (10 s):** "Meet Ravi, 27, Hyderabad. His ₹3,450 bike EMI bounced, though the money was sitting in his other account. It cost him ₹1,298." (Ravi is our demo persona.)
2. **Proof (10 s):** turn on **airplane mode** on camera. "Everything you'll see runs on this phone."
3. **Home (15 s):** free to spend ₹6,300, ₹242/day, the "1 bill short" chip. Today's tip: "₹2,350 short for Bike EMI — tap to fix."
4. **The fix (20 s):** tap the tip to see "Move ₹2,350 SBI → ICICI by Thu 6 pm". Open Forecast and turn on **Simulate rescue**; the line turns green.
5. **The phone rings (20 s):** Settings → Fast-forward. The full-screen call plays your promise clip, then the alert in your language.
6. **Ask by voice (30 s):** tap the orb and say **"ఈ ₹15,000 ఫోన్ కొనొచ్చా?"** → "Not now" plus the safe date, spoken in Telugu. Then say the same thing in Hindi: the same answer, in Hindi. Then "How much did I spend on food?" or "Motivate me, I'm behind on my Goa goal".
7. **Insights (15 s):** spent this month, then Tools → What-if: slide "salary 7 days late" and watch a bill fall short.
8. **After a bounce (10 s):** the cost, the retry date, "6 days left" before the credit report, and the lender letter.
9. **Goals (10 s):** the Goa photo, 44%, "4 of 5 weeks", and the Sunday check-in.
10. **Proof (15 s):** Settings → Privacy ("0 bytes sent", no INTERNET permission); tap the version 5 times to open Stats (model load and reply time, 2.5% → 94.5%); Accuracy check.
11. **Close (10 s):** "CRED reminds you. BounceGuard protects you before you spend, in your language, on your phone."

All tested demo questions are in `reports/Demo questions 20 Dec.md`.

## 7. Answers for judges
- **"Why not CRED?"** CRED reminds you of due dates, needs the cloud and works in English. We forecast every account on the phone, warn before you spend, coach habits and speak Telugu and Hindi, offline.
- **"UPI under ₹500 stops sending SMS?"** Big payments still send SMS. Every SMS carries the balance, so we know the total of small spends in between. We read UPI app notifications with permission, and you can log cash in one line. We lose detail, not the balance.
- **"Where is the AI?"** Our own fine-tuned FunctionGemma on the phone went from 2.5% to 94.5% right actions on held-out questions. It understands mixed Telugu, Hindi and English and reads messy SMS. It never calculates numbers; the engines do.
- **"Is it financial advice?"** No. No products are named, the health targets are general rules of thumb, and it's labelled "Not financial advice".
- **"Business model?"** Free for users. Lenders and banks pay to reduce bounces with a white-label version that still keeps data on the phone. Later, optional premium coaching.
- **"Privacy?"** No internet permission at all, an encrypted database, SMS text never stored, app lock, and delete-all.

## 8. Honest limits (say these if asked)
- **Spoken accuracy:** about 8 in 10 spoken questions are understood right, versus 94.5% for typed ones. Unclear ones get 3 options; nothing is written without a Yes.
- **Reply time:** about 3–4 s on our Moto G45 test phone. The spec targets 1.5 s on the iQOO 16, which is still to be measured.
- **Accuracy screen:** the "50/50 SMS" score is on our own labelled set; on 10 new formats the parser read 5.
- **Language review:** a native speaker still needs to review the Telugu and Hindi text.
- **App size:** the app is about 720 MB, because the models and voices are bundled.

## 9. What's still missing from the build spec (audit of all 28 sections, 20 Dec)
Built: all 6 features, the 3 core modules, demo mode, privacy, accuracy, stats and the UPI reader. The gaps left:

- **Changed by our decision:**
  - Onboarding asks 6 questions (not 8).
  - One app language; spoken answers follow the language you speak.
  - Piper voices instead of recorded team clips.
  - Hand-drawn charts instead of the Vico library.
  - SharedPreferences instead of DataStore.
  - One app module instead of 10 feature modules.
- **Not built (bigger):**
  - Credit-card purchases checked against the card's due date.
  - A "savings account" that counts toward goals.
  - A bill on two accounts ("which one?").
  - "Not mine to plan" accounts.
  - A per-account bank-app picker.
  - Compose UI tests.
  - A 24-hour alarm run on the iQOO 16.
- **Partly built:**
  - Salary detection only matches "SALARY".
  - Rent detection needs rent from onboarding.
  - Free-trial detection needs both signals.
  - Profile data in preferences is not encrypted; the SMS-derived database is.
  - The model gets no profile summary.
  - No live transcript while you speak.
- **Still to do before release:**
  - A native-speaker review of the Telugu and Hindi.
  - Measure reply time on the iQOO 16.
  - Build the release APK and confirm it has no INTERNET permission.
  - Rehearse the demo 3 times.

## 10. Where things are
- **App build:** `backups/BounceGuard-demo-ready-2.apk` (installed on the test phone, 20 Dec ~17:47).
- **Screenshots:** `reports/final-shots/` and `reports/style-compare/`.
- **History and decisions:** `PROJECT_CONTEXT.md`. Requirement checklist: `reports/Requirements check 20 Dec.md`.
