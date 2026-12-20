# BounceGuard pitch: speaker script


- **Full script:** about 1,640 words, so about 11–12 minutes at a calm pace.
- **Short version (about 2–3 minutes):** say only the **bold first paragraph** of each slide, plus the results paragraph on the Money Brain slide.

## 1. BounceGuard (cover)  (~33 s)

**Good morning. We are Team Against Default, and this is BounceGuard: a money coach that lives on your phone.**

It reads the bank SMS you already get, looks ahead at every account, and warns you before something goes wrong, not after.

Everything you’ll see is a real build, running on a real Android phone in airplane mode. That’s the Home screen on the right, and the home-screen widget on the left.

Let me start with a person.

## 2. Ravi had the money. His EMI still bounced.  (~50 s)

**Meet Ravi: 27, Hyderabad, earning forty-two thousand a month. He’s the persona in our demo, and his month looks like millions of real ones.**

His bike EMI of ₹3,450 leaves from ICICI on Friday. ICICI has ₹1,600. His SBI salary account has twenty-seven thousand. The money exists; it’s just in the wrong account on the wrong day.

The debit fails. The bank and the lender charge him about thirteen hundred rupees, and a late mark can reach his credit report.

This isn’t rare. In November, NPCI’s own data shows about one in four auto-debit attempts came back unpaid: five crore in a single month. People aren’t short of money as often as they’re short of foresight.

## 3. Small UPI payments drain the month  (~48 s)

**The second problem is quieter: small leaks.**

India makes about eighty-two crore UPI payments a day, and eighty-six percent of shop payments are under five hundred rupees. Three in four UPI users say they spend more since UPI, and eighty percent of salaried people run out of salary before month-end.

Now the twist. From the first of January, RBI lets banks stop SMS alerts for payments of five hundred rupees or less. ICICI stops on the seventh; HDFC stops for UPI on the first.

The payments that leak the most become the hardest to see, and any app that relies only on SMS goes partly blind. I’ll show you how we handle that.

## 4. Three questions people ask every month  (~43 s)

**So what do apps offer today? We checked seven well-known money apps, from their own listings.**

Ask three everyday questions. Will my EMI clear on Friday? You get a due-date reminder, at best a voice alert the day before, but no look at the account the EMI actually leaves from, and no amount to move.

Can I afford this phone? You get a chart of last month. Am I doing okay for my age? You get a credit score, often next to a loan offer.

What’s missing is foresight, in your own language, without your bank data leaving the phone.

## 5. Meet BounceGuard  (~43 s)

**This is BounceGuard. It reads your bank SMS, builds a picture of every account, and looks thirty-five days ahead.**

It does three jobs. Foresee: it catches a bounce before it happens and gives the exact fix. Ask: you ask, by voice, can I spend this, and it answers with real rupees and dates. Grow: a health check, a salary-day plan and goal coaching every week.

And the app doesn’t even have the internet permission. Your SMS and balances stay on the phone, and our own AI model runs on the phone itself.

Let’s see each job solve a real problem.

## 6. It sees the shortfall early, and names the fix  (~59 s)

**First, foresight. This is Ravi’s real forecast screen. The engine takes the last balance from an SMS, subtracts his usual daily spending and every bill it found, and adds salary on the day it usually lands. Plain arithmetic, no AI guessing.**

That’s how it sees ICICI drop below zero on Friday the fifth, and March too. Then it names the fix: move ₹2,350 from SBI to ICICI by Thursday 6 pm. That’s the ₹1,850 gap plus a ₹500 safety buffer, from the account with the most spare money.

Before moving a rupee, Ravi taps Simulate rescue, on the right: the line redraws and February is safe. The What-if sliders test the future the same way, for example salary arriving a week late.

BounceGuard never moves money itself. It tells you exactly what to do, and you stay in control.

## 7. If the warning is missed, the phone rings  (~48 s)

**But we all ignore notifications. So BounceGuard escalates the way a good friend would: a card seven days before, a notification three days before, and two days before, at 7 pm, the phone actually rings.**

It’s a full-screen call. First you hear your own voice, a ten-second promise you recorded at setup, then the alert in Telugu, Hindi or English. At most one call a day, never at night, and it never asks for an OTP or PIN.

And if a payment still bounces, it shows the total cost, watches the retry date, counts the days before the credit report, and drafts a fee-reversal request and a letter to the lender.

## 8. Same question, three languages, one exact answer  (~46 s)

**The second job: just ask.**

Ravi taps the orb and asks, in Telugu, can I buy this fifteen-thousand-rupee phone. The answer comes in Telugu, on screen and spoken: not now. If you buy it today, SBI will be ₹6,522 short for your credit card on the twentieth. The earliest safe date is the first of March.

Now look across: the same question in Hindi and in English gets the same verdict, the same rupees, the same date. The language changes the words; the numbers come from one engine.

It handles everyday things too, like food spending, a bit of motivation, or logging cash just by saying it.

## 9. How it understands you, without the internet  (~66 s)

**Here’s what happens inside the phone. A speech model listens: IndicConformer for Telugu and Hindi, the phone’s own recogniser for English. We detect the language, then clean the words, turning number words into rupees.**

Then the heart, the Money Brain: Google’s FunctionGemma, 270 million parameters, which we fine-tuned ourselves on Telugu, Hindi, English and code-mixed money questions, plus bank SMS. It runs in eight-bit on the phone’s CPU, and its only job is to pick the right action, like check_spend with fifteen thousand. It never does the maths: Kotlin engines compute every rupee.

On 363 questions it never saw, the base model picked the right action 2.5 percent of the time; ours, 94.5. Telugu and Hindi are at 96; Hindi-English mix is our weakest at 77.

Spoken aloud it’s about 79 percent, because speech recognition adds errors. So when it’s unsure it offers three choices, and it never saves anything without a yes.

## 10. It coaches the whole month  (~56 s)

**The third job is habits, and it starts in the first minute.**

Six quick questions by voice or text: age, city, family, insurance, one goal, and the coach’s tone. Salary, rent and EMIs come from your SMS. And it replies like a coach: tell it Goa, forty thousand by June, and it says four thousand five hundred a month gets you there.

A minute later you get a health score with targets for your age and family, and one thing to do now. On salary day it suggests pots you drag and lock.

And every Sunday at 7 pm, a short goal check-in in your chosen tone, with a streak that forgives a missed week. Every reminder names the goal, because research shows that works far better than a generic nudge.

## 11. Everything runs inside the phone  (~83 s)

**Here’s the whole system. The dashed line is the phone, and nothing crosses it: the app has no internet permission.**

Bank SMS, UPI app notifications with your permission, and your voice come in. Readers turn SMS into numbers: rules first, and the Money Brain for formats the rules can’t read. The SMS text itself is never stored, only the numbers, in an encrypted SQLCipher database with its key in the Android Keystore. Kotlin engines do every calculation, and you see it on Home, the widget, alerts and the call.

Four problems were hard: making a tiny model understand Tenglish, making sure the AI never invents a balance, getting warnings through Android’s battery limits, and the five-hundred-rupee SMS change, which we handle with UPI notifications, the balance printed in every SMS, and a spoken cash log. We lose some detail, never the balance.

And it runs today on an ordinary mid-range test phone: the model loads in under four seconds, the app uses about 360 megabytes, and replies take three to five and a half seconds. Our target on the iQOO 16 is one and a half seconds, and we’ll measure that at the finale.

## 12. Where BounceGuard sits among today’s money apps  (~42 s)

**How do we compare? Everything here comes from each app’s own listing. Not claimed means the listing doesn’t say it, and we haven’t tested these apps. CRED and axio are excellent at what they do.**

The closest to us is PaisaWatch: a low-balance alert and a voice alert the day before, in ten languages, at ₹149 a month. That proves people want this.

We add the next layer: a forecast of the exact account, the exact fix, warnings that end in a call, spoken answers in Telugu and Hindi, and no internet permission at all, free for the user.

## 13. Free for people. Paid by lenders.  (~56 s)

**So who pays? The people who lose money when a debit bounces: lenders and banks. In November alone, ₹50,249 crore of auto-debits came back unpaid, and each one means a retry and a collection effort.**

A white-label BounceGuard for their borrowers reduces that, and the borrower’s data still stays on their phone. That’s our plan; we haven’t signed a lender yet.

For users it stays free, with no ads and no loans, and with no servers, a new user costs us almost nothing.

Today all six features are built. At the finale we measure it on the iQOO 16. Next: the UPI reader as a setup step, a Keep tap before any found bill counts, and a coach that speaks first. Later: lender pilots, and versions for farmers and gold-loan borrowers.

## 14. Before you spend. In your language. On your phone.  (~31 s)

**Let’s go back to Ravi. His EMI bounced because nobody looked ahead for him.**

With BounceGuard, his phone saw it days early, told him exactly what to move, rang him when he forgot, and answered his questions in Telugu, all in airplane mode.

Every screen here runs today on a real Android phone. BounceGuard: before you spend, in your language, on your phone.

Thank you. We’d love to show you the live demo.
