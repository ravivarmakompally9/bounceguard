"""
Builds the Money Brain dataset (build spec 7.5): voice-style requests in Telugu, Hindi, English and
code-mixed Tenglish / Hinglish, plus bank SMS -> record_transaction. All examples are written by us
(no user data). Splits: test uses templates and SMS formats the model never sees in training.
Run: .venv/bin/python train/make_dataset.py   -> train/data/{train,val,test}.jsonl
"""
import json, os, random, re

R = random.Random(20261219)
OUT = os.path.join(os.path.dirname(__file__), "data")
LANGS = ["en", "te", "hi", "tg", "hg"]   # tg = Tenglish (Telugu in Latin letters), hg = Hinglish

# ---------------- amounts, written the way people say them ----------------
TE_NUM = {100: "వంద", 200: "రెండు వందలు", 300: "మూడు వందలు", 500: "ఐదు వందలు", 1000: "వెయ్యి", 2000: "రెండు వేలు",
          3000: "మూడు వేలు", 5000: "ఐదు వేలు", 10000: "పది వేలు", 15000: "పదిహేను వేలు", 20000: "ఇరవై వేలు",
          25000: "ఇరవై ఐదు వేలు", 50000: "యాభై వేలు", 100000: "లక్ష", 200000: "రెండు లక్షలు"}
HI_NUM = {100: "सौ", 200: "दो सौ", 300: "तीन सौ", 500: "पाँच सौ", 1000: "हज़ार", 2000: "दो हज़ार", 3000: "तीन हज़ार",
          5000: "पाँच हज़ार", 10000: "दस हज़ार", 15000: "पंद्रह हज़ार", 20000: "बीस हज़ार", 25000: "पच्चीस हज़ार",
          50000: "पचास हज़ार", 100000: "एक लाख", 200000: "दो लाख"}
TG_NUM = {100: "vanda", 200: "rendu vandalu", 500: "aidu vandalu", 1000: "veyyi", 2000: "rendu velu", 5000: "aidu velu",
          10000: "padi velu", 15000: "padihenu velu", 20000: "iravai velu", 50000: "yabhai velu", 100000: "oka laksha"}
HG_NUM = {100: "sau", 200: "do sau", 500: "paanch sau", 1000: "hazaar", 2000: "do hazaar", 5000: "paanch hazaar",
          10000: "das hazaar", 15000: "pandrah hazaar", 20000: "bees hazaar", 50000: "pachaas hazaar", 100000: "ek lakh"}
EN_NUM = {100: "a hundred", 200: "two hundred", 500: "five hundred", 1000: "one thousand", 2000: "two thousand",
          5000: "five thousand", 10000: "ten thousand", 15000: "fifteen thousand", 20000: "twenty thousand", 50000: "fifty thousand"}

def amounts(kind):
    small = [40, 50, 60, 80, 100, 120, 150, 180, 200, 250, 300, 350, 400, 450, 500, 600, 750, 800, 900]
    mid = [1000, 1200, 1500, 1800, 2000, 2500, 3000, 3500, 4000, 4500, 5000, 6000, 7000, 7500, 8000, 9000]
    big = [10000, 12000, 15000, 18000, 20000, 25000, 30000, 35000, 40000, 45000, 50000, 60000, 75000, 80000,
           100000, 120000, 150000, 200000]
    return {"small": small, "mid": mid + big[:6], "big": mid + big, "any": small + mid + big}[kind]

def indian(n):
    s = str(n)
    if len(s) <= 3: return s
    head, tail = s[:-3], s[-3:]
    parts = []
    while len(head) > 2: parts.insert(0, head[-2:]); head = head[:-2]
    if head: parts.insert(0, head)
    return ",".join(parts) + "," + tail

def say_amount(v, lang):
    """One spoken/written form of rupees v in this language."""
    opts = [f"₹{indian(v)}", f"{v}"]
    if lang in ("en", "tg", "hg"):
        opts += [f"Rs {v}", f"rs.{indian(v)}"]
        if v >= 1000 and v % 1000 == 0 and v < 100000: opts += [f"{v // 1000}k", f"{v // 1000}K", f"{v // 1000} thousand"]
        if v >= 1000 and v % 500 == 0 and v % 1000 and v < 100000: opts += [f"{v / 1000:g}k"]
        if v >= 100000 and v % 10000 == 0: opts += [f"{v / 100000:g} lakh", f"{v / 100000:g}L"]
    if lang == "en":
        opts += [f"{v} rupees"] + ([EN_NUM[v]] if v in EN_NUM else [])
    if lang == "te":
        opts += [f"{v} రూపాయలు", f"₹{indian(v)} రూపాయలు"] + ([TE_NUM[v]] * 2 if v in TE_NUM else [])
    if lang == "hi":
        opts += [f"{v} रुपये", f"₹{indian(v)} रुपये"] + ([HI_NUM[v]] * 2 if v in HI_NUM else [])
    if lang == "tg":
        opts += [f"{v} rupayalu"] + ([TG_NUM[v]] * 2 if v in TG_NUM else [])
        if v >= 1000 and v % 1000 == 0 and v < 100000: opts += [f"{v // 1000} velu"]
    if lang == "hg":
        opts += [f"{v} rupaye"] + ([HG_NUM[v]] * 2 if v in HG_NUM else [])
        if v >= 1000 and v % 1000 == 0 and v < 100000: opts += [f"{v // 1000} hazaar"]
    return R.choice(opts)

# ---------------- slot vocabularies: (phrase, canonical value) ----------------
V = {
 "when": {
  "en": [("today", "today"), ("right now", "today"), ("now", "today"), ("tomorrow", "tomorrow"), ("this week", "this_week"),
         ("after salary", "after_salary"), ("after my salary comes", "after_salary"), ("once salary is credited", "after_salary"), ("next month", "next_month")],
  "te": [("ఈ రోజు", "today"), ("ఇప్పుడు", "today"), ("రేపు", "tomorrow"), ("ఈ వారం", "this_week"), ("జీతం వచ్చాక", "after_salary"),
         ("శాలరీ వచ్చిన తర్వాత", "after_salary"), ("వచ్చే నెల", "next_month")],
  "hi": [("आज", "today"), ("अभी", "today"), ("कल", "tomorrow"), ("इस हफ़्ते", "this_week"), ("सैलरी आने के बाद", "after_salary"),
         ("तनख्वाह मिलने के बाद", "after_salary"), ("अगले महीने", "next_month")],
  "tg": [("ippudu", "today"), ("ee roju", "today"), ("today", "today"), ("repu", "tomorrow"), ("ee week", "this_week"),
         ("salary vachaka", "after_salary"), ("salary padda tarvata", "after_salary"), ("next month", "next_month"), ("vache nela", "next_month")],
  "hg": [("aaj", "today"), ("abhi", "today"), ("kal", "tomorrow"), ("is hafte", "this_week"), ("is week", "this_week"),
         ("salary aane ke baad", "after_salary"), ("salary ke baad", "after_salary"), ("agle mahine", "next_month"), ("next month", "next_month")]},
 "item": {
  "en": ["phone", "laptop", "pair of shoes", "watch", "headphones", "TV", "jacket", "mixer", "cycle", "gift"],
  "te": ["ఫోన్", "ల్యాప్‌టాప్", "షూస్", "వాచ్", "హెడ్‌ఫోన్స్", "టీవీ", "చీర", "బహుమతి"],
  "hi": ["फ़ोन", "लैपटॉप", "जूते", "घड़ी", "हेडफ़ोन", "टीवी", "जैकेट", "तोहफ़ा"],
  "tg": ["phone", "laptop", "shoes", "watch", "headphones", "TV", "saree", "gift"],
  "hg": ["phone", "laptop", "joote", "ghadi", "headphones", "TV", "jacket", "gift"]},
 "acct": {l: [("SBI", "sbi"), ("ICICI", "icici"), ("HDFC", "hdfc"), ("Axis", "axis"), ("Kotak", "kotak")] for l in LANGS},
 "bill": {
  "en": [("bike EMI", "bike emi"), ("phone EMI", "phone emi"), ("rent", "rent"), ("credit card bill", "card"), ("card bill", "card"),
         ("car EMI", "car emi"), ("home loan EMI", "home loan emi"), ("SIP", "sip"), ("insurance premium", "insurance"),
         ("Netflix", "netflix"), ("all my EMIs", "all_emis"), ("EMIs", "all_emis"), ("all my bills", "all"), ("bills", "all")],
  "te": [("బైక్ EMI", "bike emi"), ("ఫోన్ EMI", "phone emi"), ("రెంట్", "rent"), ("అద్దె", "rent"), ("క్రెడిట్ కార్డ్ బిల్", "card"),
         ("కార్ EMI", "car emi"), ("SIP", "sip"), ("ఇన్సూరెన్స్", "insurance"), ("అన్ని EMIలు", "all_emis"), ("EMIలు", "all_emis"),
         ("అన్ని బిల్లులు", "all")],
  "hi": [("बाइक EMI", "bike emi"), ("फ़ोन EMI", "phone emi"), ("किराया", "rent"), ("रेंट", "rent"), ("क्रेडिट कार्ड बिल", "card"),
         ("कार EMI", "car emi"), ("SIP", "sip"), ("इंश्योरेंस", "insurance"), ("सारी EMI", "all_emis"), ("EMI", "all_emis"), ("सारे बिल", "all")],
  "tg": [("bike EMI", "bike emi"), ("phone EMI", "phone emi"), ("rent", "rent"), ("adde", "rent"), ("card bill", "card"),
         ("car EMI", "car emi"), ("SIP", "sip"), ("insurance", "insurance"), ("anni EMIs", "all_emis"), ("EMIs", "all_emis"), ("anni bills", "all")],
  "hg": [("bike EMI", "bike emi"), ("phone EMI", "phone emi"), ("rent", "rent"), ("kiraya", "rent"), ("card bill", "card"),
         ("car EMI", "car emi"), ("SIP", "sip"), ("insurance", "insurance"), ("saari EMIs", "all_emis"), ("EMIs", "all_emis"), ("saare bills", "all")]},
 "meter": {
  "en": [("savings rate", "savings_rate"), ("savings", "savings_rate"), ("emergency fund", "buffer"), ("buffer", "buffer"), ("insurance", "insurance"),
         ("investments", "investing"), ("EMI load", "emi_income"), ("rent ratio", "rent_income"), ("bill payments", "bills_on_time")],
  "te": [("సేవింగ్స్", "savings_rate"), ("పొదుపు", "savings_rate"), ("ఎమర్జెన్సీ ఫండ్", "buffer"), ("ఇన్సూరెన్స్", "insurance"),
         ("ఇన్వెస్ట్‌మెంట్స్", "investing"), ("EMI భారం", "emi_income"), ("బిల్లుల చెల్లింపు", "bills_on_time")],
  "hi": [("बचत", "savings_rate"), ("सेविंग्स", "savings_rate"), ("इमरजेंसी फ़ंड", "buffer"), ("इंश्योरेंस", "insurance"), ("निवेश", "investing"),
         ("EMI का बोझ", "emi_income"), ("बिल भुगतान", "bills_on_time")],
  "tg": [("savings", "savings_rate"), ("podupu", "savings_rate"), ("emergency fund", "buffer"), ("insurance", "insurance"),
         ("investments", "investing"), ("EMI bharam", "emi_income")],
  "hg": [("savings", "savings_rate"), ("bachat", "savings_rate"), ("emergency fund", "buffer"), ("insurance", "insurance"),
         ("investment", "investing"), ("EMI ka bojh", "emi_income")]},
 "xitem": {
  "en": [("Netflix", "netflix"), ("my savings", "savings_rate"), ("free to spend", "free_to_spend"), ("this SMS charge", "sms_charge"),
         ("PlayMax", "playmax"), ("Spotify", "spotify"), ("my health score", "health_score"), ("my emergency buffer", "buffer"), ("bike EMI", "bike emi")],
  "te": [("నెట్‌ఫ్లిక్స్", "netflix"), ("Netflix", "netflix"), ("నా సేవింగ్స్", "savings_rate"), ("ఫ్రీ టు స్పెండ్", "free_to_spend"),
         ("SMS ఛార్జ్", "sms_charge"), ("PlayMax", "playmax"), ("హెల్త్ స్కోర్", "health_score")],
  "hi": [("नेटफ़्लिक्स", "netflix"), ("Netflix", "netflix"), ("मेरी बचत", "savings_rate"), ("फ़्री टू स्पेंड", "free_to_spend"),
         ("SMS चार्ज", "sms_charge"), ("PlayMax", "playmax"), ("हेल्थ स्कोर", "health_score")],
  "tg": [("Netflix", "netflix"), ("naa savings", "savings_rate"), ("free to spend", "free_to_spend"), ("SMS charge", "sms_charge"),
         ("PlayMax", "playmax"), ("Spotify", "spotify"), ("health score", "health_score")],
  "hg": [("Netflix", "netflix"), ("meri savings", "savings_rate"), ("free to spend", "free_to_spend"), ("SMS charge", "sms_charge"),
         ("PlayMax", "playmax"), ("Spotify", "spotify"), ("health score", "health_score")]},
 "goal": {
  "en": [("Goa trip", "goa"), ("Goa", "goa"), ("new bike", "bike"), ("wedding", "wedding"), ("laptop", "laptop"), ("emergency fund", "emergency"), ("new phone", "phone")],
  "te": [("గోవా ట్రిప్", "goa"), ("గోవా", "goa"), ("కొత్త బైక్", "bike"), ("పెళ్ళి", "wedding"), ("ల్యాప్‌టాప్", "laptop"), ("ఎమర్జెన్సీ ఫండ్", "emergency")],
  "hi": [("गोवा ट्रिप", "goa"), ("गोवा", "goa"), ("नई बाइक", "bike"), ("शादी", "wedding"), ("लैपटॉप", "laptop"), ("इमरजेंसी फ़ंड", "emergency")],
  "tg": [("Goa trip", "goa"), ("Goa", "goa"), ("kotha bike", "bike"), ("pelli", "wedding"), ("laptop", "laptop"), ("emergency fund", "emergency")],
  "hg": [("Goa trip", "goa"), ("Goa", "goa"), ("nayi bike", "bike"), ("shaadi", "wedding"), ("laptop", "laptop"), ("emergency fund", "emergency")]},
 "month": {
  "en": [("June", "jun"), ("December", "dec"), ("March", "mar"), ("August", "aug"), ("October", "oct"), ("next April", "apr")],
  "te": [("జూన్", "jun"), ("డిసెంబర్", "dec"), ("మార్చ్", "mar"), ("ఆగస్టు", "aug"), ("అక్టోబర్", "oct")],
  "hi": [("जून", "jun"), ("दिसंबर", "dec"), ("मार्च", "mar"), ("अगस्त", "aug"), ("अक्टूबर", "oct")],
  "tg": [("June", "jun"), ("December", "dec"), ("March", "mar"), ("August", "aug")],
  "hg": [("June", "jun"), ("December", "dec"), ("March", "mar"), ("August", "aug")]},
 "cashthing": {
  "en": [("auto", "transport"), ("bus ticket", "transport"), ("cab", "transport"), ("tea", "food"), ("lunch", "food"), ("snacks", "food"),
         ("vegetables", "groceries"), ("milk", "groceries"), ("medicine", "health"), ("doctor", "health"), ("shirt", "shopping"), ("haircut", "other")],
  "te": [("ఆటో", "transport"), ("బస్సు", "transport"), ("టీ", "food"), ("భోజనం", "food"), ("టిఫిన్", "food"), ("కూరగాయలు", "groceries"),
         ("పాలు", "groceries"), ("మందులు", "health"), ("డాక్టర్", "health"), ("షర్ట్", "shopping")],
  "hi": [("ऑटो", "transport"), ("बस", "transport"), ("चाय", "food"), ("खाना", "food"), ("नाश्ता", "food"), ("सब्ज़ी", "groceries"),
         ("दूध", "groceries"), ("दवाई", "health"), ("डॉक्टर", "health"), ("कपड़े", "shopping")],
  "tg": [("auto", "transport"), ("bus", "transport"), ("tea", "food"), ("lunch", "food"), ("tiffin", "food"), ("kooragayalu", "groceries"),
         ("paalu", "groceries"), ("mandulu", "health"), ("doctor", "health"), ("shirt", "shopping")],
  "hg": [("auto", "transport"), ("bus", "transport"), ("chai", "food"), ("khana", "food"), ("nashta", "food"), ("sabzi", "groceries"),
         ("doodh", "groceries"), ("dawai", "health"), ("doctor", "health"), ("kapde", "shopping")]},
 "city": {
  "en": [("Hyderabad", "Hyderabad"), ("Vijayawada", "Vijayawada"), ("Bengaluru", "Bengaluru"), ("Pune", "Pune"), ("Delhi", "Delhi"), ("Chennai", "Chennai"), ("Warangal", "Warangal")],
  "te": [("హైదరాబాద్", "Hyderabad"), ("విజయవాడ", "Vijayawada"), ("వరంగల్", "Warangal"), ("బెంగళూరు", "Bengaluru"), ("విశాఖపట్నం", "Visakhapatnam")],
  "hi": [("हैदराबाद", "Hyderabad"), ("दिल्ली", "Delhi"), ("पुणे", "Pune"), ("लखनऊ", "Lucknow"), ("जयपुर", "Jaipur")],
  "tg": [("Hyderabad", "Hyderabad"), ("Vijayawada", "Vijayawada"), ("Warangal", "Warangal"), ("Guntur", "Guntur"), ("Bangalore", "Bengaluru")],
  "hg": [("Delhi", "Delhi"), ("Pune", "Pune"), ("Lucknow", "Lucknow"), ("Noida", "Noida"), ("Hyderabad", "Hyderabad")]},
}

def slot(name, lang):
    vals = V[name][lang]
    v = R.choice(vals)
    return v if isinstance(v, tuple) else (v, v)

# ---------------- templates: (text, args). "$x" in args = canonical value of slot {x} ----------------
# Slots: {amt} amount, {when}, {item}, {acct}, {bill}, {meter}, {x}=xitem, {goal}, {month}, {thing}=cashthing, {city}, {age}, {n}, {d}
T = {
 "check_spend": {
  "en": [("Can I buy a {amt} {item}?", {"amount": "$amt"}), ("Can I spend {amt} {when}?", {"amount": "$amt", "when": "$when"}),
         ("Is it okay to buy a {item} for {amt} {when}?", {"amount": "$amt", "when": "$when"}), ("Should I spend {amt} on a {item}?", {"amount": "$amt"}),
         ("Do I have {amt} to spare for a {item}?", {"amount": "$amt"}), ("can i afford {amt} {when}", {"amount": "$amt", "when": "$when"}),
         ("I want a {item} worth {amt}, is that fine?", {"amount": "$amt"}), ("Can I take {amt} from {acct} for a {item}?", {"amount": "$amt", "from_account": "$acct"}),
         ("Will spending {amt} {when} hurt my bills?", {"amount": "$amt", "when": "$when"}), ("Is a {amt} {item} affordable for me?", {"amount": "$amt"})],
  "te": [("ఈ {amt} {item} కొనొచ్చా?", {"amount": "$amt"}), ("{when} {amt} ఖర్చు పెట్టొచ్చా?", {"amount": "$amt", "when": "$when"}),
         ("{amt} పెట్టి {item} కొనాలనుకుంటున్నా, కొనొచ్చా?", {"amount": "$amt"}), ("{when} {item} కొనడానికి {amt} ఉందా?", {"amount": "$amt", "when": "$when"}),
         ("{amt} ఖర్చు చేస్తే ఏమైనా ఇబ్బందా?", {"amount": "$amt"}), ("{acct} నుండి {amt} తీయొచ్చా?", {"amount": "$amt", "from_account": "$acct"}),
         ("{item} కి {amt} పెట్టడం సరైనదేనా?", {"amount": "$amt"})],
  "hi": [("क्या मैं {amt} का {item} ले सकता हूँ?", {"amount": "$amt"}), ("{when} {amt} खर्च कर सकता हूँ?", {"amount": "$amt", "when": "$when"}),
         ("{item} {amt} में ख़रीदूँ क्या?", {"amount": "$amt"}), ("{amt} खर्च करूँ तो चलेगा?", {"amount": "$amt"}),
         ("{when} {item} के लिए {amt} है क्या?", {"amount": "$amt", "when": "$when"}), ("{acct} से {amt} निकाल सकता हूँ?", {"amount": "$amt", "from_account": "$acct"}),
         ("क्या {amt} का {item} लेना ठीक रहेगा?", {"amount": "$amt"})],
  "tg": [("{amt} {item} konocha?", {"amount": "$amt"}), ("{when} {amt} kharchu pettocha?", {"amount": "$amt", "when": "$when"}),
         ("{item} {amt} ki konala, ok na?", {"amount": "$amt"}), ("{amt} spend cheyyocha {when}?", {"amount": "$amt", "when": "$when"}),
         ("naaku {amt} {item} konadaniki untaya?", {"amount": "$amt"}), ("{acct} nundi {amt} teeyocha?", {"amount": "$amt", "from_account": "$acct"}),
         ("{amt} pedithe problem avtunda?", {"amount": "$amt"})],
  "hg": [("{amt} ka {item} le sakta hoon?", {"amount": "$amt"}), ("{when} {amt} kharch kar sakta hoon kya?", {"amount": "$amt", "when": "$when"}),
         ("{item} lena hai {amt} ka, chalega?", {"amount": "$amt"}), ("kya main {amt} spend kar sakti hoon {when}?", {"amount": "$amt", "when": "$when"}),
         ("{acct} se {amt} nikal sakta hoon?", {"amount": "$amt", "from_account": "$acct"}), ("{amt} lagaun {item} pe? theek rahega?", {"amount": "$amt"})]},
 "check_bill": {
  "en": [("Is there enough for my {bill}?", {"bill": "$bill"}), ("Will my {bill} go through?", {"bill": "$bill"}), ("Am I okay for the {bill}?", {"bill": "$bill"}),
         ("Will the {bill} bounce?", {"bill": "$bill"}), ("check my {bill}", {"bill": "$bill"}), ("Do I have money for the {bill} this month?", {"bill": "$bill"}),
         ("Is my {bill} covered?", {"bill": "$bill"})],
  "te": [("{bill} కి బ్యాలెన్స్ సరిపోతుందా?", {"bill": "$bill"}), ("{bill} కట్టడానికి డబ్బులు ఉన్నాయా?", {"bill": "$bill"}),
         ("{bill} బౌన్స్ అవుతుందా?", {"bill": "$bill"}), ("నా {bill} సేఫా?", {"bill": "$bill"}), ("{bill} కి సరిపడా డబ్బు ఉందా?", {"bill": "$bill"})],
  "hi": [("{bill} के लिए पैसे काफ़ी हैं?", {"bill": "$bill"}), ("मेरी {bill} कट जाएगी ना?", {"bill": "$bill"}), ("{bill} बाउंस तो नहीं होगी?", {"bill": "$bill"}),
         ("{bill} का क्या हाल है?", {"bill": "$bill"}), ("{bill} भरने लायक पैसा है?", {"bill": "$bill"})],
  "tg": [("{bill} ki balance saripotunda?", {"bill": "$bill"}), ("{bill} bounce avtunda?", {"bill": "$bill"}), ("naa {bill} safe aa?", {"bill": "$bill"}),
         ("{bill} kattadaniki dabbulu unnaya?", {"bill": "$bill"}), ("{bill} ki enough money undaa?", {"bill": "$bill"})],
  "hg": [("{bill} ke liye paise hain na?", {"bill": "$bill"}), ("{bill} bounce toh nahi hogi?", {"bill": "$bill"}), ("mera {bill} safe hai?", {"bill": "$bill"}),
         ("{bill} ka balance theek hai?", {"bill": "$bill"}), ("{bill} bharne ke paise hain?", {"bill": "$bill"})]},
 "free_to_spend": {
  "en": [("How much can I spend?", {}), ("What's my free money till salary?", {}), ("How much is left to spend?", {}), ("what's my daily budget", {}),
         ("How much can I spend per day?", {}), ("What can I safely spend this month?", {}), ("how much money do I have free", {})],
  "te": [("నేను ఎంత ఖర్చు పెట్టొచ్చు?", {}), ("జీతం వరకు ఎంత మిగిలింది?", {}), ("రోజుకి ఎంత ఖర్చు చేయొచ్చు?", {}), ("ఖర్చుకి ఎంత ఉంది?", {}),
         ("ఈ నెల ఎంత వాడుకోవచ్చు?", {})],
  "hi": [("मैं कितना खर्च कर सकता हूँ?", {}), ("सैलरी तक कितना बचा है?", {}), ("रोज़ कितना खर्च करूँ?", {}), ("खर्च के लिए कितना है?", {}),
         ("इस महीने कितना उड़ा सकता हूँ?", {})],
  "tg": [("entha kharchu pettochu?", {}), ("salary varaku entha undi?", {}), ("rojuki entha spend cheyyochu?", {}), ("free ga entha undi?", {}),
         ("ee month entha vaadukovachu?", {})],
  "hg": [("kitna kharch kar sakta hoon?", {}), ("salary tak kitna bacha hai?", {}), ("roz ka budget kitna hai?", {}), ("free paisa kitna hai?", {}),
         ("is mahine kitna uda sakta hoon?", {})]},
 "list_bills": {
  "en": [("What bills are due this week?", {"period": "week"}), ("Show my EMIs this month", {"period": "month", "type": "emi"}),
         ("List my subscriptions", {"type": "subscription"}), ("Which payments are coming up?", {}), ("card bills this month", {"period": "month", "type": "card"}),
         ("What do I have to pay this month?", {"period": "month"}), ("show all my EMIs", {"type": "emi"})],
  "te": [("ఈ వారం ఏ బిల్లులు ఉన్నాయి?", {"period": "week"}), ("ఈ నెల నా EMIలు చూపించు", {"period": "month", "type": "emi"}),
         ("నా సబ్‌స్క్రిప్షన్లు ఏంటి?", {"type": "subscription"}), ("ఈ నెల ఏమేం కట్టాలి?", {"period": "month"}), ("రాబోయే చెల్లింపులు చూపించు", {})],
  "hi": [("इस हफ़्ते कौन से बिल हैं?", {"period": "week"}), ("इस महीने की EMI दिखाओ", {"period": "month", "type": "emi"}),
         ("मेरे सब्सक्रिप्शन दिखाओ", {"type": "subscription"}), ("इस महीने क्या क्या भरना है?", {"period": "month"}), ("आने वाले पेमेंट बताओ", {})],
  "tg": [("ee week bills enti?", {"period": "week"}), ("ee month EMIs chupinchu", {"period": "month", "type": "emi"}),
         ("naa subscriptions list cheyyi", {"type": "subscription"}), ("ee nela emi emi kattali?", {"period": "month"}), ("upcoming payments chupinchu", {})],
  "hg": [("is hafte ke bills batao", {"period": "week"}), ("is mahine ki EMIs dikhao", {"period": "month", "type": "emi"}),
         ("mere subscriptions dikhao", {"type": "subscription"}), ("is mahine kya kya bharna hai?", {"period": "month"}), ("aane wale payments batao", {})]},
 "bounce_status": {
  "en": [("My {bill} bounced, what now?", {"bill": "$bill"}), ("What happened to my {bill} payment?", {"bill": "$bill"}),
         ("The EMI bounced, what should I do?", {}), ("How much will the bounce cost me?", {}), ("my {bill} got returned, help", {"bill": "$bill"})],
  "te": [("నా {bill} బౌన్స్ అయింది, ఇప్పుడు ఏం చేయాలి?", {"bill": "$bill"}), ("బౌన్స్ అయింది, ఏం చేయాలి?", {}),
         ("{bill} రిటర్న్ అయింది ఎందుకు?", {"bill": "$bill"}), ("బౌన్స్ ఛార్జీలు ఎంత?", {})],
  "hi": [("मेरी {bill} बाउंस हो गई, अब क्या करूँ?", {"bill": "$bill"}), ("पेमेंट बाउंस हो गया, क्या करूँ?", {}),
         ("{bill} रिटर्न क्यों हुई?", {"bill": "$bill"}), ("बाउंस का कितना चार्ज लगेगा?", {})],
  "tg": [("naa {bill} bounce ayindi, ippudu em cheyali?", {"bill": "$bill"}), ("bounce ayindi em cheyali?", {}),
         ("{bill} return ayindi enduku?", {"bill": "$bill"}), ("bounce charges entha?", {})],
  "hg": [("meri {bill} bounce ho gayi, ab kya karun?", {"bill": "$bill"}), ("payment bounce ho gaya, kya karun?", {}),
         ("{bill} return kyun hui?", {"bill": "$bill"}), ("bounce ka charge kitna lagega?", {})]},
 "health_status": {
  "en": [("How healthy am I financially?", {}), ("What's my money health score?", {}), ("Am I doing okay with money?", {}), ("How is my {meter}?", {"meter": "$meter"}),
         ("Show my {meter} meter", {"meter": "$meter"}), ("Is my {meter} good enough?", {"meter": "$meter"})],
  "te": [("నా డబ్బు ఆరోగ్యం ఎలా ఉంది?", {}), ("నా హెల్త్ స్కోర్ ఎంత?", {}), ("నా {meter} ఎలా ఉంది?", {"meter": "$meter"}), ("{meter} సరిపోతుందా?", {"meter": "$meter"})],
  "hi": [("मेरी फ़ाइनेंशियल हेल्थ कैसी है?", {}), ("मेरा हेल्थ स्कोर क्या है?", {}), ("मेरा {meter} कैसा है?", {"meter": "$meter"}), ("{meter} ठीक है क्या?", {"meter": "$meter"})],
  "tg": [("naa money health ela undi?", {}), ("naa health score entha?", {}), ("naa {meter} ela undi?", {"meter": "$meter"}), ("{meter} saripotunda?", {"meter": "$meter"})],
  "hg": [("meri money health kaisi hai?", {}), ("mera health score kya hai?", {}), ("mera {meter} kaisa hai?", {"meter": "$meter"}), ("{meter} theek hai kya?", {"meter": "$meter"})]},
 "explain": {
  "en": [("Why is {x} red?", {"item": "$x"}), ("Why did {x} go up?", {"item": "$x"}), ("Explain {x}", {"item": "$x"}), ("What is {x}?", {"item": "$x"}),
         ("Why is {x} so high?", {"item": "$x"}), ("Tell me more about {x}", {"item": "$x"})],
  "te": [("{x} ఎందుకు పెరిగింది?", {"item": "$x"}), ("{x} ఎందుకు ఎరుపుగా ఉంది?", {"item": "$x"}), ("ఈ {x} ఏంటి?", {"item": "$x"}), ("{x} గురించి చెప్పు", {"item": "$x"})],
  "hi": [("{x} क्यों बढ़ गया?", {"item": "$x"}), ("{x} लाल क्यों है?", {"item": "$x"}), ("ये {x} क्या है?", {"item": "$x"}), ("{x} समझाओ", {"item": "$x"})],
  "tg": [("{x} enduku perigindi?", {"item": "$x"}), ("{x} enduku red lo undi?", {"item": "$x"}), ("ee {x} enti?", {"item": "$x"}), ("{x} gurinchi cheppu", {"item": "$x"})],
  "hg": [("{x} kyun badha?", {"item": "$x"}), ("{x} red kyun hai?", {"item": "$x"}), ("ye {x} kya hai?", {"item": "$x"}), ("{x} samjhao", {"item": "$x"})]},
 "what_if": {
  "en": [("What if my salary is {d} days late?", {"event": "salary_late", "days": "$d"}), ("What if salary comes {d} days late", {"event": "salary_late", "days": "$d"}),
         ("What if I get a surprise bill of {amt}?", {"event": "big_expense", "amount": "$amt"}), ("What if I spend {amt} on something big?", {"event": "big_expense", "amount": "$amt"}),
         ("what happens if salary is delayed by {d} days", {"event": "salary_late", "days": "$d"})],
  "te": [("జీతం {d} రోజులు ఆలస్యం అయితే?", {"event": "salary_late", "days": "$d"}), ("{amt} సడన్ ఖర్చు వస్తే ఏమవుతుంది?", {"event": "big_expense", "amount": "$amt"}),
         ("శాలరీ {d} రోజులు లేట్ అయితే ఏమవుతుంది?", {"event": "salary_late", "days": "$d"})],
  "hi": [("अगर सैलरी {d} दिन लेट हो तो?", {"event": "salary_late", "days": "$d"}), ("अगर अचानक {amt} का खर्च आ जाए तो?", {"event": "big_expense", "amount": "$amt"}),
         ("तनख्वाह {d} दिन देर से आए तो क्या होगा?", {"event": "salary_late", "days": "$d"})],
  "tg": [("salary {d} days late aithe?", {"event": "salary_late", "days": "$d"}), ("{amt} sudden kharchu vaste em avtundi?", {"event": "big_expense", "amount": "$amt"}),
         ("jeetham {d} rojulu late aithe em avtundi?", {"event": "salary_late", "days": "$d"})],
  "hg": [("agar salary {d} din late ho toh?", {"event": "salary_late", "days": "$d"}), ("agar achanak {amt} ka kharcha aa jaye toh?", {"event": "big_expense", "amount": "$amt"}),
         ("salary {d} din der se aaye toh kya hoga?", {"event": "salary_late", "days": "$d"})]},
 "log_cash": {
  "en": [("Spent {amt} cash on {thing}", {"amount": "$amt", "category": "$thing"}), ("Paid {amt} for {thing} in cash", {"amount": "$amt", "category": "$thing"}),
         ("Log {amt} cash for {thing}", {"amount": "$amt", "category": "$thing"}), ("cash {amt} {thing}", {"amount": "$amt", "category": "$thing"}),
         ("I gave {amt} cash for {thing}", {"amount": "$amt", "category": "$thing"})],
  "te": [("{thing} కి {amt} ఇచ్చా", {"amount": "$amt", "category": "$thing"}), ("{thing} కి {amt} క్యాష్ ఖర్చు", {"amount": "$amt", "category": "$thing"}),
         ("{amt} {thing} కి పెట్టా", {"amount": "$amt", "category": "$thing"}), ("క్యాష్ లో {thing} కి {amt}", {"amount": "$amt", "category": "$thing"})],
  "hi": [("{thing} के {amt} दिए", {"amount": "$amt", "category": "$thing"}), ("{thing} पर {amt} कैश खर्च किए", {"amount": "$amt", "category": "$thing"}),
         ("{amt} {thing} में गए", {"amount": "$amt", "category": "$thing"}), ("कैश से {thing} के लिए {amt}", {"amount": "$amt", "category": "$thing"})],
  "tg": [("{thing} ki {amt} ichanu", {"amount": "$amt", "category": "$thing"}), ("{thing} ki {amt} cash kharchu", {"amount": "$amt", "category": "$thing"}),
         ("{amt} {thing} ki pettanu", {"amount": "$amt", "category": "$thing"}), ("cash lo {thing} ki {amt}", {"amount": "$amt", "category": "$thing"})],
  "hg": [("{thing} ke {amt} diye", {"amount": "$amt", "category": "$thing"}), ("{thing} pe {amt} cash kharch kiye", {"amount": "$amt", "category": "$thing"}),
         ("{amt} {thing} mein gaye", {"amount": "$amt", "category": "$thing"}), ("cash se {thing} ke liye {amt}", {"amount": "$amt", "category": "$thing"})]},
 "salary_plan": {
  "en": [("Show my salary plan", {"action": "show"}), ("Lock my salary plan", {"action": "lock"}), ("Put {amt} in savings from salary", {"action": "change", "pot": "savings", "amount": "$amt"}),
         ("Change my goals pot to {amt}", {"action": "change", "pot": "goals", "amount": "$amt"}), ("Make the spending pot {amt}", {"action": "change", "pot": "spending", "amount": "$amt"}),
         ("How is my salary split?", {"action": "show"})],
  "te": [("నా జీతం ప్లాన్ చూపించు", {"action": "show"}), ("జీతం ప్లాన్ లాక్ చేయి", {"action": "lock"}), ("సేవింగ్స్ లో {amt} పెట్టు", {"action": "change", "pot": "savings", "amount": "$amt"}),
         ("ఖర్చుల పాట్ {amt} చేయి", {"action": "change", "pot": "spending", "amount": "$amt"})],
  "hi": [("मेरा सैलरी प्लान दिखाओ", {"action": "show"}), ("सैलरी प्लान लॉक करो", {"action": "lock"}), ("बचत में {amt} डालो", {"action": "change", "pot": "savings", "amount": "$amt"}),
         ("खर्च वाला हिस्सा {amt} करो", {"action": "change", "pot": "spending", "amount": "$amt"})],
  "tg": [("naa salary plan chupinchu", {"action": "show"}), ("salary plan lock cheyyi", {"action": "lock"}), ("savings lo {amt} pettu", {"action": "change", "pot": "savings", "amount": "$amt"}),
         ("goals pot {amt} cheyyi", {"action": "change", "pot": "goals", "amount": "$amt"})],
  "hg": [("mera salary plan dikhao", {"action": "show"}), ("salary plan lock karo", {"action": "lock"}), ("savings mein {amt} daalo", {"action": "change", "pot": "savings", "amount": "$amt"}),
         ("goals pot {amt} kar do", {"action": "change", "pot": "goals", "amount": "$amt"})]},
 "add_reminder": {
  "en": [("Remind me on salary day to move {amt} to {acct}", {"trigger": "salary_day", "text": "move money to {acct}", "amount": "$amt"}),
         ("Remind me before the card bill", {"trigger": "before_bill", "text": "card bill"}), ("Remind me every week to check my spending", {"trigger": "weekly", "text": "check spending"}),
         ("Remind me tomorrow to cancel Netflix", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("Set a reminder for rent on salary day", {"trigger": "salary_day", "text": "pay rent"})],
  "te": [("జీతం రోజు {acct} కి {amt} పంపమని గుర్తు చేయి", {"trigger": "salary_day", "text": "move money to {acct}", "amount": "$amt"}),
         ("కార్డ్ బిల్ ముందు గుర్తు చేయి", {"trigger": "before_bill", "text": "card bill"}), ("ప్రతి వారం ఖర్చులు చూడమని గుర్తు చేయి", {"trigger": "weekly", "text": "check spending"}),
         ("రేపు Netflix క్యాన్సల్ చేయమని గుర్తు చేయి", {"trigger": "tomorrow", "text": "cancel Netflix"})],
  "hi": [("सैलरी वाले दिन {acct} में {amt} डालने की याद दिलाना", {"trigger": "salary_day", "text": "move money to {acct}", "amount": "$amt"}),
         ("कार्ड बिल से पहले याद दिलाना", {"trigger": "before_bill", "text": "card bill"}), ("हर हफ़्ते खर्च देखने की याद दिलाना", {"trigger": "weekly", "text": "check spending"}),
         ("कल Netflix कैंसल करने की याद दिलाना", {"trigger": "tomorrow", "text": "cancel Netflix"})],
  "tg": [("salary roju {acct} ki {amt} pampamani remind cheyyi", {"trigger": "salary_day", "text": "move money to {acct}", "amount": "$amt"}),
         ("card bill mundu remind cheyyi", {"trigger": "before_bill", "text": "card bill"}), ("prathi week kharchulu chudamani remind cheyyi", {"trigger": "weekly", "text": "check spending"}),
         ("repu Netflix cancel cheyyamani gurthu cheyyi", {"trigger": "tomorrow", "text": "cancel Netflix"})],
  "hg": [("salary wale din {acct} mein {amt} daalne ka remind karna", {"trigger": "salary_day", "text": "move money to {acct}", "amount": "$amt"}),
         ("card bill se pehle yaad dilana", {"trigger": "before_bill", "text": "card bill"}), ("har hafte kharcha check karne ka reminder lagao", {"trigger": "weekly", "text": "check spending"}),
         ("kal Netflix cancel karne ki yaad dilana", {"trigger": "tomorrow", "text": "cancel Netflix"})]},
 "goal_status": {
  "en": [("How much have I saved for {goal}?", {"goal": "$goal"}), ("How is my {goal} goal going?", {"goal": "$goal"}), ("Am I on track for {goal}?", {"goal": "$goal"}),
         ("How are my goals doing?", {}), ("{goal} savings status", {"goal": "$goal"})],
  "te": [("{goal} కి ఎంత సేవ్ చేశాను?", {"goal": "$goal"}), ("{goal} గోల్ ఎలా ఉంది?", {"goal": "$goal"}), ("నా గోల్స్ ఎలా ఉన్నాయి?", {}), ("{goal} కి ఇంకా ఎంత కావాలి?", {"goal": "$goal"})],
  "hi": [("{goal} के लिए कितना बचाया?", {"goal": "$goal"}), ("{goal} गोल कैसा चल रहा है?", {"goal": "$goal"}), ("मेरे गोल्स कैसे चल रहे हैं?", {}), ("{goal} के लिए और कितना चाहिए?", {"goal": "$goal"})],
  "tg": [("{goal} ki entha save chesanu?", {"goal": "$goal"}), ("{goal} goal ela undi?", {"goal": "$goal"}), ("naa goals ela unnayi?", {}), ("{goal} ki inka entha kavali?", {"goal": "$goal"})],
  "hg": [("{goal} ke liye kitna bachaya?", {"goal": "$goal"}), ("{goal} goal kaisa chal raha hai?", {"goal": "$goal"}), ("mere goals kaise chal rahe hain?", {}), ("{goal} ke liye aur kitna chahiye?", {"goal": "$goal"})]},
 "add_goal": {
  "en": [("I want to save {amt} for {goal} by {month}", {"name": "$goal", "target_amount": "$amt", "by_date": "$month"}), ("New goal: {goal}, {amt}, by {month}", {"name": "$goal", "target_amount": "$amt", "by_date": "$month"}),
         ("Save {amt} for a {goal}", {"name": "$goal", "target_amount": "$amt"}), ("Start a goal for {goal}", {"name": "$goal"})],
  "te": [("{month} లోపు {goal} కోసం {amt} సేవ్ చేయాలి", {"name": "$goal", "target_amount": "$amt", "by_date": "$month"}), ("{goal} కోసం {amt} గోల్ పెట్టు", {"name": "$goal", "target_amount": "$amt"}),
         ("{goal} కోసం కొత్త గోల్", {"name": "$goal"})],
  "hi": [("{month} तक {goal} के लिए {amt} बचाना है", {"name": "$goal", "target_amount": "$amt", "by_date": "$month"}), ("{goal} के लिए {amt} का गोल बनाओ", {"name": "$goal", "target_amount": "$amt"}),
         ("{goal} का नया गोल", {"name": "$goal"})],
  "tg": [("{month} lopu {goal} kosam {amt} save cheyali", {"name": "$goal", "target_amount": "$amt", "by_date": "$month"}), ("{goal} kosam {amt} goal pettu", {"name": "$goal", "target_amount": "$amt"}),
         ("{goal} kosam new goal", {"name": "$goal"})],
  "hg": [("{month} tak {goal} ke liye {amt} bachana hai", {"name": "$goal", "target_amount": "$amt", "by_date": "$month"}), ("{goal} ke liye {amt} ka goal banao", {"name": "$goal", "target_amount": "$amt"}),
         ("{goal} ka naya goal", {"name": "$goal"})]},
 "set_profile": {
  "en": [("I am {age}, I work in IT in {city}", {"age": "$age", "job": "salaried", "city": "$city"}), ("I'm {age} years old and self-employed", {"age": "$age", "job": "self_employed"}),
         ("{n} people depend on me", {"dependants": "$n"}), ("I have health insurance but no term insurance", {"health_ins": True, "term_ins": False}),
         ("I invest every month in a SIP", {"invests_monthly": True}), ("Talk to me in Telugu", {"language": "te"}), ("Be funny with me", {"tone": "funny"}),
         ("Be strict with me", {"tone": "strict"}), ("I drive for Swiggy, I'm {age}", {"age": "$age", "job": "gig"})],
  "te": [("నేను {age}, IT లో పని, {city}", {"age": "$age", "job": "salaried", "city": "$city"}), ("నాకు {n} మంది ఆధారపడి ఉన్నారు", {"dependants": "$n"}),
         ("నాకు హెల్త్ ఇన్సూరెన్స్ ఉంది", {"health_ins": True}), ("తెలుగులో మాట్లాడు", {"language": "te"}), ("నేను ప్రతి నెల SIP లో పెడతాను", {"invests_monthly": True}),
         ("సరదాగా మాట్లాడు", {"tone": "funny"}), ("నాకు {age} ఏళ్ళు, సొంత వ్యాపారం", {"age": "$age", "job": "self_employed"})],
  "hi": [("मैं {age} साल का हूँ, {city} में नौकरी करता हूँ", {"age": "$age", "job": "salaried", "city": "$city"}), ("मेरे ऊपर {n} लोग निर्भर हैं", {"dependants": "$n"}),
         ("मेरे पास हेल्थ इंश्योरेंस है", {"health_ins": True}), ("हिंदी में बात करो", {"language": "hi"}), ("मैं हर महीने SIP करता हूँ", {"invests_monthly": True}),
         ("थोड़ा सख़्ती से बात करो", {"tone": "strict"}), ("मेरी उम्र {age} है, अपना काम करता हूँ", {"age": "$age", "job": "self_employed"})],
  "tg": [("nenu {age}, IT lo pani, {city}", {"age": "$age", "job": "salaried", "city": "$city"}), ("naaku {n} dependants unnaru", {"dependants": "$n"}),
         ("naaku health insurance undi", {"health_ins": True}), ("funny ga matladu", {"tone": "funny"}), ("English lo matladu", {"language": "en"}),
         ("nenu prathi nela SIP chestanu", {"invests_monthly": True})],
  "hg": [("main {age} saal ka hoon, {city} mein job karta hoon", {"age": "$age", "job": "salaried", "city": "$city"}), ("mere upar {n} log depend hain", {"dependants": "$n"}),
         ("mere paas term insurance nahi hai", {"term_ins": False}), ("strict raho mere saath", {"tone": "strict"}), ("Hindi mein baat karo", {"language": "hi"}),
         ("main har mahine SIP karta hoon", {"invests_monthly": True})]},
 "coach": {
  "en": [("Roast me for my Swiggy spending", {"kind": "overspend_food", "tone": "funny"}), ("Scold me for shopping too much", {"kind": "overspend_shopping", "tone": "strict"}),
         ("Cheer me up, I saved money this week", {"kind": "saved_well", "tone": "gentle"}), ("Push me, I'm behind on my {goal} goal", {"kind": "goal_behind", "tone": "strict", "goal": "$goal"}),
         ("Give me a pep talk for salary day", {"kind": "salary_day"})],
  "te": [("స్విగ్గీ ఖర్చుల మీద నన్ను ఆటపట్టించు", {"kind": "overspend_food", "tone": "funny"}), ("షాపింగ్ ఎక్కువ చేశా, తిట్టు", {"kind": "overspend_shopping", "tone": "strict"}),
         ("ఈ వారం సేవ్ చేశా, మెచ్చుకో", {"kind": "saved_well", "tone": "gentle"}), ("{goal} గోల్ లో వెనకబడ్డా, మోటివేట్ చేయి", {"kind": "goal_behind", "goal": "$goal"})],
  "hi": [("Swiggy पर खर्च के लिए मेरी खिंचाई करो", {"kind": "overspend_food", "tone": "funny"}), ("ज़्यादा शॉपिंग की, डाँटो मुझे", {"kind": "overspend_shopping", "tone": "strict"}),
         ("इस हफ़्ते बचत की, शाबाशी दो", {"kind": "saved_well", "tone": "gentle"}), ("{goal} गोल में पीछे हूँ, मोटिवेट करो", {"kind": "goal_behind", "goal": "$goal"})],
  "tg": [("Swiggy kharchula meeda nannu roast cheyyi", {"kind": "overspend_food", "tone": "funny"}), ("shopping ekkuva chesa, tittu", {"kind": "overspend_shopping", "tone": "strict"}),
         ("ee week save chesa, mechhuko", {"kind": "saved_well", "tone": "gentle"}), ("{goal} goal lo venakabadda, motivate cheyyi", {"kind": "goal_behind", "goal": "$goal"})],
  "hg": [("Swiggy kharche pe meri kheenchai karo", {"kind": "overspend_food", "tone": "funny"}), ("bahut shopping ki, daanto mujhe", {"kind": "overspend_shopping", "tone": "strict"}),
         ("is hafte bachat ki, shabaashi do", {"kind": "saved_well", "tone": "gentle"}), ("{goal} goal mein peeche hoon, motivate karo", {"kind": "goal_behind", "goal": "$goal"})]},
 "clarify": {
  "en": [("money", {"options": ["free_to_spend", "check_bill", "goal_status"]}), ("help", {"options": ["free_to_spend", "check_bill", "goal_status"]}),
         ("EMI", {"options": ["check_bill", "list_bills", "bounce_status"]}), ("hmm what about that", {"options": ["free_to_spend", "check_bill", "goal_status"]})],
  "te": [("డబ్బు", {"options": ["free_to_spend", "check_bill", "goal_status"]}), ("సహాయం", {"options": ["free_to_spend", "check_bill", "goal_status"]}),
         ("EMI సంగతి", {"options": ["check_bill", "list_bills", "bounce_status"]})],
  "hi": [("पैसा", {"options": ["free_to_spend", "check_bill", "goal_status"]}), ("मदद", {"options": ["free_to_spend", "check_bill", "goal_status"]}),
         ("EMI का क्या", {"options": ["check_bill", "list_bills", "bounce_status"]})],
  "tg": [("dabbulu", {"options": ["free_to_spend", "check_bill", "goal_status"]}), ("help kavali", {"options": ["free_to_spend", "check_bill", "goal_status"]}),
         ("EMI sangathi enti", {"options": ["check_bill", "list_bills", "bounce_status"]})],
  "hg": [("paisa", {"options": ["free_to_spend", "check_bill", "goal_status"]}), ("help chahiye", {"options": ["free_to_spend", "check_bill", "goal_status"]}),
         ("EMI ka kya", {"options": ["check_bill", "list_bills", "bounce_status"]})]},
}

AMT_KIND = {"check_spend": "big", "what_if": "mid", "log_cash": "small", "salary_plan": "mid", "add_reminder": "mid", "add_goal": "big"}

def fill(func, lang, text, args):
    vals = {}
    def sub(m):
        k = m.group(1)
        if k == "amt":
            v = R.choice(amounts(AMT_KIND.get(func, "any"))); vals[k] = v; return say_amount(v, lang)
        if k == "age": v = R.randint(21, 45); vals[k] = v; return str(v)
        if k == "n": v = R.randint(1, 5); vals[k] = v; return str(v)
        if k == "d": v = R.choice([2, 3, 4, 5, 7, 10]); vals[k] = v; return str(v)
        name = {"x": "xitem", "thing": "cashthing"}.get(k, k)
        phrase, canon = slot(name, lang)
        vals[k] = canon
        return phrase
    out = re.sub(r"\{(\w+)\}", sub, text)
    real = {}
    for a, v in args.items():
        if isinstance(v, str) and v.startswith("$"): real[a] = vals[v[1:]]
        elif isinstance(v, str) and "{acct}" in v: real[a] = v.replace("{acct}", {"sbi": "SBI", "icici": "ICICI", "hdfc": "HDFC", "axis": "Axis", "kotak": "Kotak"}[vals["acct"]])
        else: real[a] = v
    # light noise: lower-case / no question mark, like speech-to-text output
    if lang in ("en", "tg", "hg") and R.random() < 0.3: out = out.lower()
    if R.random() < 0.25: out = out.rstrip("?")
    return out, real

# ---------------- SMS -> record_transaction ----------------
MERCH = ["SWIGGY", "ZOMATO", "AMAZON PAY", "BAJAJ FIN", "NETFLIX COM", "RAPIDO", "UBER INDIA", "DMART", "BLINKIT", "LAKSHMI K", "JIO RECHARGE",
         "BILLDESK*SPTFY", "CRED CLUB", "MEDPLUS", "IRCTC", "APOLLO PHARMACY", "BIGBASKET", "PHONEPE MERCHANT", "RAMESH KIRANA", "HPCL FUEL"]
PAYERS = ["ACME SOFTWARE PVT LTD SALARY", "RAVI KUMAR", "SURESH REDDY", "INFOTECH SOLUTIONS SALARY", "PRIYA S", "REFUND AMAZON"]
MON = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]

def money(p, commas=True, dec=True):
    r, ps = divmod(p, 100)
    s = indian(r) if commas else str(r)
    return s + (f".{ps:02d}" if dec else "")

def num(p):  # canonical rupees number for the target
    return p // 100 if p % 100 == 0 else round(p / 100, 2)

def sms_example(fmt):
    l4 = f"{R.randint(1000, 9999)}"
    y, m, d = R.choice([2026, 2027]), R.randint(1, 12), R.randint(1, 28)
    debit = fmt not in ("sbi_credit", "kotak_credit")
    if debit:
        p = R.choice([R.randint(20, 999) * 100, R.randint(1000, 99999), R.randint(1, 60) * 50000, R.randint(1000, 300000) * 10])
        cp = R.choice(MERCH)
    else:
        p = R.choice([R.randint(100, 900) * 10000, R.randint(1000, 500000) * 10]); cp = R.choice(PAYERS)
    b = R.randint(50000, 9000000)
    date = f"{y}-{m:02d}-{d:02d}"
    dmy, dMy, dMy4, dmY = f"{d:02d}-{m:02d}-{y % 100:02d}", f"{d:02d}{MON[m-1]}{y % 100:02d}", f"{d:02d}-{MON[m-1]}-{y % 100:02d}", f"{d:02d}-{m:02d}-{y}"
    ref = R.randint(100000000000, 999999999999)
    args = {"account": f"x{l4}", "type": "debit" if debit else "credit", "amount": num(p), "merchant": cp, "balance": num(b), "date": date}
    t = {
     "icici_ach": f"Rs.{money(p)} debited from A/c XX{l4} on {dmy} towards {cp}. Avl Bal: Rs.{money(b)}",
     "sbi_upi": f"Dear UPI user A/C X{l4} debited by {money(p, False)} on date {dMy} trf to {cp} Refno {ref}. Avl Bal Rs.{money(b)}. If not u? call 1800111109 -SBI",
     "sbi_credit": f"Your A/c XX{l4} credited by Rs.{money(p)} on {dMy} transfer from {cp}. Avl Bal Rs.{money(b)} -SBI",
     "icici_upi": f"ICICI Bank Acct XX{l4} debited for Rs {money(p)} on {dMy4}; {cp} credited. UPI:{ref}. Avl Bal Rs {money(b)}. Call 18002662 for dispute.",
     "hdfc_sent": f"Sent Rs.{money(p)} From HDFC Bank A/C *{l4} To {cp} On {d:02d}/{m:02d}/{y % 100:02d} Ref {ref} Not You? Call 18002586161",
     "kotak_credit": f"Rs.{money(p)} credited to your Kotak Bank a/c XX{l4} on {dmy} by {cp}. Bal: Rs.{money(b)}",
     "sbi_hindi": f"आपके खाते XX{l4} से रु {money(p, False)} डेबिट किए गए, {dMy} को {cp} को UPI से। उपलब्ध शेष रु {money(b)} -SBI",
     "axis_debit": f"INR {money(p)} debited from A/c no. XX{l4} on {dmY} at {cp}. Avl Bal INR {money(b)}. -Axis Bank",
     "canara_debit": f"Your a/c XX{l4} is debited for Rs.{money(p)} on {dmY} by {cp}. Available balance Rs.{money(b)} - Canara Bank",
    }[fmt]
    if fmt == "hdfc_sent": del args["balance"]
    return t, args

SMS_TRAIN = ["icici_ach", "sbi_upi", "sbi_credit", "icici_upi", "hdfc_sent", "kotak_credit", "sbi_hindi"]
SMS_TEST_ONLY = ["axis_debit", "canara_debit"]   # bank formats the model never sees in training

def main():
    os.makedirs(OUT, exist_ok=True)
    rows = {"train": [], "val": [], "test": []}
    per_template = {"check_spend": 7, "check_bill": 6, "free_to_spend": 4, "list_bills": 3, "bounce_status": 4, "health_status": 4, "explain": 5,
                    "what_if": 6, "log_cash": 7, "salary_plan": 5, "add_reminder": 4, "goal_status": 5, "add_goal": 6, "set_profile": 4, "coach": 4, "clarify": 3}
    for func, by_lang in T.items():
        for lang in LANGS:
            temps = by_lang[lang]
            # hold out the last template of each language for the test set (unseen phrasing), if there are 4+
            held = {len(temps) - 1} if len(temps) >= 4 else set()
            for i, (text, args) in enumerate(temps):
                k = per_template[func]
                seen = set()
                for _ in range(k * 3):
                    if len([1 for _ in seen]) >= k: break
                    q, a = fill(func, lang, text, args)
                    if q in seen: continue
                    seen.add(q)
                    row = {"func": func, "lang": lang, "kind": "voice", "query": q, "call": {"name": func, "arguments": a}}
                    if i in held: rows["test"].append(row)
                    else: (rows["val"] if R.random() < 0.1 else rows["train"]).append(row)
    for fmt in SMS_TRAIN + SMS_TEST_ONLY:
        n = 70 if fmt in SMS_TRAIN else 25
        for _ in range(n):
            q, a = sms_example(fmt)
            row = {"func": "record_transaction", "lang": "sms", "kind": fmt, "query": q, "call": {"name": "record_transaction", "arguments": a}}
            if fmt in SMS_TEST_ONLY: rows["test"].append(row)
            else:
                r = R.random()
                (rows["test"] if r < 0.06 else rows["val"] if r < 0.15 else rows["train"]).append(row)
    for k, v in rows.items():
        R.shuffle(v)
        with open(os.path.join(OUT, f"{k}.jsonl"), "w", encoding="utf-8") as f:
            for r in v: f.write(json.dumps(r, ensure_ascii=False) + "\n")
    import collections
    print({k: len(v) for k, v in rows.items()})
    print("test by func:", dict(collections.Counter(r["func"] for r in rows["test"])))
    print("train by lang:", dict(collections.Counter(r["lang"] for r in rows["train"])))

if __name__ == "__main__":
    main()
