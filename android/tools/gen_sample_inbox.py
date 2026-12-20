"""Generates the demo inbox (~120 made-up bank SMS, 90 days) and its answer sheet for persona Ravi.
Story: docs in PROJECT_CONTEXT.md section 10. Demo 'today' = Wed 3 Feb 2027 09:14 (Asia/Kolkata).
Run: python3 tools/gen_sample_inbox.py   (writes core/sms/src/main/resources/demo/*.json)"""
import json, random, datetime as dt, os
random.seed(7)
D = dt.date
OUT = os.path.join(os.path.dirname(__file__), '..', 'core', 'sms', 'src', 'main', 'resources', 'demo')
TODAY = dt.datetime(2027, 2, 3, 9, 14)
msgs = []          # (datetime, sender, body, kind)
bal = {'ICICI': 4400.00, 'SBI': None}

def r(x): return f"{x:,.2f}"
def d_icici(d): return d.strftime('%d-%m-%y')
def d_icici2(d): return d.strftime('%d-%b-%y')
def d_sbi(d): return d.strftime('%d%b%y')
def at(d, h=9, m=0): return dt.datetime(d.year, d.month, d.day, h, m)

# ---------- SBI: build events first, solve the opening balance after ----------
sbi_events = []    # (datetime, delta, builder(balance)->body, sender, kind)
def sbi(dtm, delta, body, sender='VM-SBIUPI-S', kind='debit'):
    sbi_events.append((dtm, delta, body, sender, kind))

ref = [503400000000]
REF_RNG = random.Random(99)
def nref():
    ref[0] += REF_RNG.randint(1000, 99999); return ref[0]
def sbi_upi(d, h, m, amt, to, hindi=False):
    if hindi:
        sbi(at(d, h, m), -amt, lambda b, a=amt, t=to, dd=d: f"आपके खाते XX5678 से रु {a:.2f} डेबिट किए गए, {d_sbi(dd)} को {t} को UPI से। उपलब्ध शेष रु {r(b)} -SBI")
    else:
        sbi(at(d, h, m), -amt, lambda b, a=amt, t=to, dd=d: f"Dear UPI user A/C X5678 debited by {a:.2f} on date {d_sbi(dd)} trf to {t} Refno {nref()}. Avl Bal Rs.{r(b)}. If not u? call 1800111109 -SBI")
def sbi_dr(d, h, amt, what, sender='JD-SBIINB-S'):
    sbi(at(d, h, 5), -amt, lambda b, a=amt, w=what, dd=d: f"Rs.{r(a)} debited from A/c XX5678 on {d_sbi(dd)} for {w}. Avl Bal Rs.{r(b)} -SBI", sender)
def sbi_cr(d, h, amt, what, sender='JD-SBIINB-S'):
    sbi(at(d, h, 30), amt, lambda b, a=amt, w=what, dd=d: f"Your A/c XX5678 credited by Rs.{r(a)} on {d_sbi(dd)} transfer from {w}. Avl Bal Rs.{r(b)} -SBI", sender, 'credit')

# salaries (Jan, Feb) land in SBI -> account drift
sbi_cr(D(2027, 1, 1), 10, 42000, 'ACME SOFTWARE PVT LTD SALARY JAN')
sbi_cr(D(2027, 2, 1), 10, 42000, 'ACME SOFTWARE PVT LTD SALARY FEB')
sbi_cr(D(2026, 12, 10), 13, 25000, 'IMPS RAVI KUMAR ICICI XX1234 SELF')
for mth in [(2026, 12), (2027, 1), (2027, 2)]:
    sbi_upi(D(*mth, 2), 8, 40, 12000, 'LAKSHMI K')                         # rent
for mth in [(2026, 11), (2026, 12), (2027, 1)]:
    sbi_dr(D(*mth, 10), 6, 1000, 'NACH-DR-ICCL-MF SIP')                     # SIP
    sbi_dr(D(*mth, 12), 6, 2100, 'NACH-DR-HDB FIN SERV EMI')                # phone EMI
    sbi_dr(D(*mth, 15), 7, 119, 'UPI AutoPay SPOTIFY INDIA mandate', 'VM-SBIUPI-S')
for d, a in [(D(2026, 11, 8), 499), (D(2026, 12, 8), 499), (D(2027, 1, 8), 649)]:
    sbi_dr(d, 7, a, 'UPI AutoPay NETFLIX COM mandate', 'VM-SBIUPI-S')     # price hike in Jan
sbi_dr(D(2026, 12, 15), 11, 5200, 'CC PAYMENT ICICI CARD XX9012')
sbi_dr(D(2027, 1, 18), 11, 1200, 'CC PAYMENT ICICI CARD XX9012')        # partial payment
sbi_dr(D(2026, 12, 31), 23, 17.70, 'SMS ALERT CHGS QTR')                 # quarterly charge
sbi_dr(D(2027, 2, 2), 6, 1850, 'NACH-DR-FASTCREDIT')                     # zombie (loan closed in Nov)
sbi_upi(D(2027, 2, 1), 21, 3, 2, 'YT PREMIUM')                            # Rs 2 trial
sbi_upi(D(2026, 12, 24), 19, 12, 6000, 'CMR SHOPPING MALL')               # Christmas gifts
sbi_upi(D(2027, 1, 12), 20, 45, 5000, 'TSRTC SANKRANTI TRIP')            # festival travel
sbi_upi(D(2027, 1, 28), 17, 30, 5200, 'LENSKART')                         # new glasses
sbi_upi(D(2026, 12, 4), 7, 15, 1299, 'CULTFIT')                           # gym, paid by hand each month -> 'Is this a bill?'
sbi_upi(D(2027, 1, 4), 7, 10, 1299, 'CULTFIT')
for d in [D(2026, 11, 15), D(2026, 11, 29), D(2026, 12, 13), D(2026, 12, 27), D(2027, 1, 12), D(2027, 1, 26)]:
    sbi(at(d, 18, 20), -3000, lambda bb, dd=d: f"Rs.3,000.00 withdrawn at ATM SBI KONDAPUR from A/c XX5678 on {d_sbi(dd)}. Avl Bal Rs.{r(bb)} -SBI", 'JD-SBIATM-S')   # cash
# daily small spends (food / travel), median ~ Rs 380 a day
places = [('SWIGGY', 260, 640), ('ZOMATO', 240, 600), ('UBER INDIA', 180, 520), ('RAPIDO', 90, 300), ('BLINKIT', 220, 780),
          ('CHAI POINT', 60, 180), ('HYD METRO RAIL', 150, 400), ('RAMESH KIRANA STORES', 140, 760), ('DMART HYDERABAD', 420, 1200)]
day = D(2026, 11, 4); hindi_left = 3
while day <= D(2027, 2, 3):
    n = 0 if random.random() < 0.3 else 1
    if day == D(2027, 2, 3): n = 1
    for k in range(n):
        p = random.choice(places)
        amt = float(random.randrange(p[1], p[2], 2))
        h, m = (random.choice([9, 13, 14, 19, 20, 21]), random.randint(0, 59)) if day != D(2027, 2, 3) else (9, 14)
        if day == D(2027, 2, 3): p = ('SWIGGY',); amt = 186.0
        use_hi = hindi_left > 0 and day.day in (21, 23, 27) and day >= D(2026, 12, 1)
        if use_hi: hindi_left -= 1
        sbi_upi(day, h, m, amt, p[0], hindi=use_hi)
    day += dt.timedelta(days=1)
# solve SBI opening balance so the last SBI SMS (3 Feb 09:14) shows Rs 27,368.00
sbi_events.sort(key=lambda e: e[0])
net = sum(e[1] for e in sbi_events)
opening = round(27368.00 - net, 2)
b = opening; low = b
for dtm, delta, body, sender, kind in sbi_events:
    b = round(b + delta, 2); low = min(low, b)
    msgs.append((dtm, sender, body(b), kind))
assert abs(b - 27368.00) < 0.01, b
assert low > 0, ('SBI went negative', low)

# ---------- ICICI (written explicitly: bounce on 5 Dec, salary on 7 Dec, ends at Rs 1,600) ----------
def icici(dtm, sender, body, kind): msgs.append((dtm, sender, body, kind))
b = 4400.00
b -= 3450; icici(at(D(2026, 11, 5), 6, 2), 'AD-ICICIT-S', f"Rs.3,450.00 debited from A/c XX1234 on {d_icici(D(2026,11,5))} towards ACH D- BAJAJ FIN. Avl Bal: Rs.{r(b)}", 'debit')
icici(at(D(2026, 12, 5), 6, 4), 'AD-ICICIT-S', f"ACH debit of Rs.3,450.00 towards BAJAJ FIN on {d_icici(D(2026,12,5))} in A/c XX1234 has been returned due to INSUFFICIENT FUNDS. Avl Bal: Rs.{r(b)}", 'bounce')
icici(at(D(2026, 12, 5), 10, 20), 'BX-BAJAJF-S', "Dear Customer, your EMI of Rs 3,450 for loan 4TW2209381 due on 05-Dec-26 is unpaid. Bounce charge Rs 708 (incl GST) will be added. Pay at bajajfinserv.in -Bajaj Finance", 'lender')
b -= 590; icici(at(D(2026, 12, 6), 8, 0), 'AD-ICICIT-S', f"Rs.590.00 debited from A/c XX1234 on {d_icici(D(2026,12,6))} towards ACH RTN CHG INCL GST. Avl Bal: Rs.{r(b)}", 'charge')
b += 42000; icici(at(D(2026, 12, 7), 10, 12), 'AD-ICICIT-S', f"Dear Customer, your A/c XX1234 is credited with INR 42,000.00 on {d_icici2(D(2026,12,7))} by NEFT-ACME SOFTWARE PVT LTD-SALARY DEC. Avl Bal INR {r(b)}. -ICICI Bank", 'credit')
b -= 3450; icici(at(D(2026, 12, 9), 6, 1), 'AD-ICICIT-S', f"Rs.3,450.00 debited from A/c XX1234 on {d_icici(D(2026,12,9))} towards ACH D- BAJAJ FIN. Avl Bal: Rs.{r(b)}", 'debit')
b -= 25000; icici(at(D(2026, 12, 10), 13, 2), 'AD-ICICIT-S', f"Rs.25,000.00 debited from A/c XX1234 on {d_icici(D(2026,12,10))} for IMPS to A/c XX5678 (RAVI KUMAR). Avl Bal: Rs.{r(b)}", 'transfer')
b -= 8400; icici(at(D(2026, 12, 14), 11, 15), 'AD-ICICIT-S', f"ICICI Bank Acct XX1234 debited for Rs 8,400.00 on {d_icici2(D(2026,12,14))}; SRI SAI MOTORS credited. UPI:503348120931. Avl Bal Rs {r(b)}. Call 18002662 for dispute.", 'debit')   # bike service + tyres
b -= 3450; icici(at(D(2027, 1, 5), 6, 3), 'AD-ICICIT-S', f"Rs.3,450.00 debited from A/c XX1234 on {d_icici(D(2027,1,5))} towards ACH D- BAJAJ FIN. Avl Bal: Rs.{r(b)}", 'debit')
b -= 460; icici(at(D(2027, 2, 2), 18, 40), 'AD-ICICIT-S', f"ICICI Bank Acct XX1234 debited for Rs 460.00 on {d_icici2(D(2027,2,2))}; DMART HYDERABAD credited. UPI:503399812211. Avl Bal Rs 1,600.00. Call 18002662 for dispute.", 'debit')
assert abs(b - 1600) < 0.01, b

# ---------- credit card XX9012 (card spends never reduce a bank balance) ----------
card = 'AX-ICICIC-T'
def cspend(d, h, amt, merch, lim):
    msgs.append((at(d, h, 10), card, f"INR {r(amt)} spent using ICICI Bank Card XX9012 on {d_icici2(d)} on {merch}. Avl Limit: INR {r(lim)}. If not you, call 18002662.", 'card_spend'))
lim = 70000.0
for d, a, mname in [(D(2026, 11, 14), 2350, 'AMAZON PAY'), (D(2026, 11, 22), 1890, 'MYNTRA'), (D(2026, 11, 28), 960, 'HP PETROL BUNK')]:
    lim -= a; cspend(d, 15, a, mname, lim)
msgs.append((at(D(2026, 12, 1), 9, 30), card, "ICICI Bank Credit Card XX9012 statement: Total due INR 5,200.00, Min due INR 260.00, Due date 20-Dec-26.", 'card_statement'))
msgs.append((at(D(2026, 12, 15), 11, 20), card, "Payment of INR 5,200.00 received on ICICI Bank Credit Card XX9012 on 15-Dec-26. Thank you.", 'card_payment'))
lim += 5200
for d, a, mname in [(D(2026, 12, 6), 3200, 'AMAZON PAY'), (D(2026, 12, 19), 2900, 'TANISHQ'), (D(2026, 12, 27), 2300, 'MAKEMYTRIP')]:
    lim -= a; cspend(d, 16, a, mname, lim)
msgs.append((at(D(2027, 1, 1), 9, 30), card, "ICICI Bank Credit Card XX9012 statement: Total due INR 8,400.00, Min due INR 420.00, Due date 20-Jan-27.", 'card_statement'))
msgs.append((at(D(2027, 1, 18), 11, 20), card, "Payment of INR 1,200.00 received on ICICI Bank Credit Card XX9012 on 18-Jan-27. Thank you.", 'card_payment'))
lim += 1200
for d, a, mname in [(D(2027, 1, 9), 1250, 'AMAZON PAY'), (D(2027, 1, 24), 1150, 'HP PETROL BUNK')]:
    lim -= a; cspend(d, 17, a, mname, lim)
msgs.append((at(D(2027, 2, 1), 9, 30), card, "ICICI Bank Credit Card XX9012 statement: Total due INR 9,850.00, Min due INR 500.00, Due date 20-Feb-27.", 'card_statement'))
lim -= 2999; cspend(D(2027, 2, 2), 23, 2999, 'CCAVENUE*PLAYMAX', lim)    # unknown merchant, Rs 1,000+

# ---------- lender / mandate / noise ----------
msgs.append((at(D(2027, 1, 29), 11, 0), 'VM-STARHL-S', "Dear Customer, premium of Rs 8,400 for your health policy 11223344 is due on 14-Mar-27. Renew on time to keep your cover active. -Star Health", 'premium_due'))
msgs.append((at(D(2026, 11, 20), 12, 0), 'VM-FSTCRD-S', "Dear Customer, your loan A/c FC20231187 with FastCredit is now CLOSED. Thank you for banking with us. NOC will be emailed.", 'loan_closed'))
msgs.append((at(D(2027, 2, 1), 21, 2), 'VM-SBIUPI-S', "UPI AutoPay mandate created for YT PREMIUM, max Rs.149.00, monthly, from A/C X5678. To revoke, open your UPI app. -SBI", 'mandate'))
msgs.append((at(D(2027, 2, 2), 23, 9), 'AX-ICICIO-T', "482913 is the OTP for your transaction of INR 2,999.00 at CCAVENUE*PLAYMAX on card XX9012. Do not share it with anyone. -ICICI Bank", 'otp'))
for d, s, t in [(D(2026, 11, 18), 'AD-ICICIP-P', "Pre-approved personal loan up to Rs 5,00,000 at 10.5%! Apply in 2 mins. T&C apply."),
                (D(2026, 12, 21), 'VK-SBICRD-P', "Get 10X reward points on SBI Card this Christmas! Apply now."),
                (D(2027, 1, 14), 'JM-BLNKIT-P', "Sankranti sale! Flat Rs 150 off on orders above Rs 799. Use code KITE150.")]:
    msgs.append((at(d, 12, 0), s, t, 'promo'))

_dup = next(m for m in msgs if m[1] == 'VM-SBIUPI-S' and m[0].date() == D(2027, 1, 20))
msgs.append((_dup[0], _dup[1], _dup[2], 'duplicate'))
msgs.sort(key=lambda m: m[0])
inbox = [{'id': i + 1, 'sender': s, 'receivedAt': t.strftime('%Y-%m-%dT%H:%M:00+05:30'), 'body': b, 'label': k}
         for i, (t, s, b, k) in enumerate(msgs)]
os.makedirs(OUT, exist_ok=True)
json.dump({'persona': 'Ravi, 27, Hyderabad, salaried', 'today': '2027-02-03T09:14:00+05:30', 'note': 'Made-up sample SMS for demo mode. Never written to the phone inbox.', 'messages': inbox},
          open(os.path.join(OUT, 'sample_inbox.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)

# usual daily spend, defined exactly as the engine does: median over the last 60 days (zero days included)
# of discretionary debits (UPI spends and ATM cash) that are not bills, rent, own-account transfers or charges.
import re as _re, statistics as _st, collections as _co
_day = _co.defaultdict(float)
for _m in [m for m in inbox if m['label'] != 'duplicate']:
    _b = _m['body']
    if _m['sender'] in ('VM-SBIUPI-S', 'JD-SBIATM-S', 'AD-ICICIT-S') and ('trf to' in _b or 'withdrawn at ATM' in _b or 'UPI:' in _b or 'UPI से' in _b) and 'LAKSHMI K' not in _b and 'AutoPay' not in _b:
        _a = float(_re.search(r'(?:debited by|withdrawn at ATM.*?|Rs |रु )\s?([\d,]+\.\d\d)', _b).group(1).replace(',', '')) if 'withdrawn' not in _b else float(_re.search(r'Rs\.([\d,]+\.\d\d) withdrawn', _b).group(1).replace(',', ''))
        _day[_m['receivedAt'][:10]] += _a
_start = dt.date(2027, 2, 3) - dt.timedelta(days=60)
USUAL = round(_st.median([_day.get(str(_start + dt.timedelta(days=i)), 0.0) for i in range(60)]))
answer = {
  'today': '2027-02-03T09:14:00+05:30',
  'counts': {'total': len(inbox), 'bankKept': sum(1 for m in inbox if m['label'] not in ('promo', 'otp')), 'duplicates': 1, 'promo': 3, 'otp': 1, 'hindi': sum(1 for m in inbox if 'उपलब्ध' in m['body'])},
  'accounts': [
    {'bank': 'ICICI', 'last4': '1234', 'balance': 1600.00, 'balanceSeen': '2027-02-02T18:40:00+05:30'},
    {'bank': 'SBI', 'last4': '5678', 'balance': 27368.00, 'balanceSeen': '2027-02-03T09:14:00+05:30', 'openingBalance': opening}],
  'salary': {'amount': 42000, 'day': 1, 'lastAccounts': ['ICICI', 'SBI', 'SBI'], 'drift': True},
  'bills': [
    {'name': 'Bike EMI', 'kind': 'emi', 'account': 'ICICI', 'amount': 3450, 'cadence': 'monthly', 'nextDue': '2027-02-05', 'merchantKey': 'BAJAJ FIN'},
    {'name': 'Netflix', 'kind': 'subscription', 'account': 'SBI', 'amount': 649, 'cadence': 'monthly', 'nextDue': '2027-02-08', 'previousAmount': 499},
    {'name': 'SIP', 'kind': 'sip', 'account': 'SBI', 'amount': 1000, 'cadence': 'monthly', 'nextDue': '2027-02-10'},
    {'name': 'Phone EMI', 'kind': 'emi', 'account': 'SBI', 'amount': 2100, 'cadence': 'monthly', 'nextDue': '2027-02-12'},
    {'name': 'Spotify', 'kind': 'subscription', 'account': 'SBI', 'amount': 119, 'cadence': 'monthly', 'nextDue': '2027-02-15'},
    {'name': 'Credit card XX9012', 'kind': 'card', 'account': 'SBI', 'amount': 9850, 'minDue': 500, 'cadence': 'monthly', 'nextDue': '2027-02-20'},
    {'name': 'Rent', 'kind': 'rent', 'account': 'SBI', 'amount': 12000, 'cadence': 'monthly', 'nextDue': '2027-03-02', 'lastPaid': '2027-02-02'},
    {'name': 'SMS alert charge', 'kind': 'charge', 'account': 'SBI', 'amount': 17.70, 'cadence': 'quarterly', 'nextDue': '2027-03-31', 'detectedBy': 'keyword (seen once)'},
    {'name': 'Health insurance', 'kind': 'insurance', 'account': None, 'amount': 8400, 'cadence': 'yearly', 'nextDue': '2027-03-14', 'detectedBy': 'premium-due SMS'}],
  'candidates': [{'merchantKey': 'CULTFIT', 'amount': 1299, 'dates': ['2026-12-04', '2027-01-04'], 'account': 'SBI'}],
  'billsBeforeSalary': {'total': 17168, 'items': ['Bike EMI', 'Netflix', 'SIP', 'Phone EMI', 'Spotify', 'Credit card XX9012']},
  'shortfall': {'account': 'ICICI', 'bill': 'Bike EMI', 'due': '2027-02-05', 'amount': 2350, 'safetyBuffer': 500, 'fix': {'from': 'SBI', 'amount': 2350, 'deadline': '2027-02-04T18:00:00+05:30'}},
  'freeToSpend': {'balances': 28968, 'billsBeforeSalary': 17168, 'goalThisMonth': 4500, 'buffer': 1000, 'value': 6300, 'daysToSalary': 26, 'perDay': 242, 'usualDaily': USUAL, 'colour': 'amber' if 242 < USUAL else 'green'},
  'alerts': [
    {'type': 'price_hike', 'item': 'Netflix', 'from': 499, 'to': 649},
    {'type': 'trial', 'item': 'YT PREMIUM', 'signal': 'Rs 2 debit + mandate created', 'turnsPaidAround': '2027-02-08'},
    {'type': 'zombie', 'item': 'FASTCREDIT', 'amount': 1850, 'closedOn': '2026-11-20'},
    {'type': 'unknown_debit', 'item': 'CCAVENUE*PLAYMAX', 'amount': 2999, 'reportBy': '2027-02-05'},
    {'type': 'card_min', 'card': 'XX9012', 'paid': 1200, 'of': 8400},
    {'type': 'bounce', 'bill': 'Bike EMI', 'date': '2026-12-05', 'reason': 'funds', 'bankCharge': 590, 'lenderCharge': 708, 'totalCost': 1298},
    {'type': 'drift', 'salaryNow': 'SBI', 'emiAccount': 'ICICI'}],
  # profile: 27, salaried, no dependants -> buffer target 4 months, needs health cover. 4 green + 3 red = 400 / 7 = 57 (Coping)
  'health': {'profile': {'age': 27, 'job': 'salaried', 'dependants': 0},
             'meters': {'emiToIncome': {'pct': 13, 'level': 'green'}, 'rentToIncome': {'pct': 29, 'level': 'green'}, 'savingsRate': {'level': 'red'},
                        'buffer': {'level': 'red', 'targetMonths': 4}, 'billsOnTime': {'level': 'red', 'reason': '1 bounce on 5 Dec'},
                        'insurance': {'level': 'green'}, 'investing': {'level': 'green', 'sipMonths': 3}},
             'score': 57, 'band': 'Coping'},
  'goal': {'name': 'Goa trip', 'target': 40000, 'saved': 17500, 'byDate': '2027-06-30', 'monthly': 4500},
}
json.dump(answer, open(os.path.join(OUT, 'answer_sheet.json'), 'w', encoding='utf-8'), ensure_ascii=False, indent=1)
print('messages', len(inbox), 'sbi opening', opening, 'sbi lowest', low, 'counts', answer['counts'])
