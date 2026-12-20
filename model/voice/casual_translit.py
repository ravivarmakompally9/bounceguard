"""Casual Tenglish / Hinglish (English letters) → Telugu / Devanagari script, for making spoken training audio.
"bike EMI ki balance saripotunda" → "బైక్ ఈఎంఐ కి బ్యాలెన్స్ సరిపోతుందా". Rule-based: a money-word dictionary for
English words, then greedy casual-spelling rules for Telugu/Hindi words. Numbers become words (the voices misread digits)."""
import re

LOAN = {  # English words people say inside Telugu/Hindi sentences: (Telugu, Hindi)
 "bike": ("బైక్", "बाइक"), "emi": ("ఈఎంఐ", "ईएमआई"), "emis": ("ఈఎంఐలు", "ईएमआई"), "balance": ("బ్యాలెన్స్", "बैलेंस"), "salary": ("సాలరీ", "सैलरी"),
 "phone": ("ఫోన్", "फ़ोन"), "rent": ("రెంట్", "रेंट"), "bill": ("బిల్", "बिल"), "bills": ("బిల్స్", "बिल्स"), "card": ("కార్డ్", "कार्ड"), "credit": ("క్రెడిట్", "क्रेडिट"),
 "save": ("సేవ్", "सेव"), "saving": ("సేవింగ్", "सेविंग"), "savings": ("సేవింగ్స్", "सेविंग्स"), "trip": ("ట్రిప్", "ट्रिप"), "goa": ("గోవా", "गोवा"),
 "netflix": ("నెట్‌ఫ్లిక్స్", "नेटफ्लिक्स"), "sbi": ("ఎస్బీఐ", "एसबीआई"), "icici": ("ఐసీఐసీఐ", "आईसीआईसीआई"), "hdfc": ("హెచ్‌డీఎఫ్‌సీ", "एचडीएफसी"),
 "upi": ("యూపీఐ", "यूपीआई"), "month": ("మంత్", "मंथ"), "today": ("టుడే", "टुडे"), "budget": ("బడ్జెట్", "बजट"), "loan": ("లోన్", "लोन"),
 "insurance": ("ఇన్సూరెన్స్", "इंश्योरेंस"), "account": ("అకౌంట్", "अकाउंट"), "bank": ("బ్యాంక్", "बैंक"), "goal": ("గోల్", "गोल"), "plan": ("ప్లాన్", "प्लान"),
 "safe": ("సేఫ్", "सेफ"), "buffer": ("బఫర్", "बफ़र"), "health": ("హెల్త్", "हेल्थ"), "check": ("చెక్", "चेक"), "cash": ("క్యాష్", "कैश"), "spend": ("స్పెండ్", "स्पेंड"),
 "dependants": ("డిపెండెంట్స్", "डिपेंडेंट्स"), "job": ("జాబ్", "जॉब"), "sip": ("సిప్", "सिप"), "mutual": ("మ్యూచువల్", "म्यूचुअल"), "fund": ("ఫండ్", "फंड"),
 "gym": ("జిమ్", "जिम"), "cultfit": ("కల్ట్‌ఫిట్", "कल्टफिट"), "spotify": ("స్పాటిఫై", "स्पॉटिफ़ाई"), "jio": ("జియో", "जियो"), "airtel": ("ఎయిర్‌టెల్", "एयरटेल"),
 "swiggy": ("స్విగ్గీ", "स्विगी"), "zomato": ("జొమాటో", "ज़ोमैटो"), "amazon": ("అమెజాన్", "अमेज़न"), "flipkart": ("ఫ్లిప్‌కార్ట్", "फ्लिपकार्ट"), "petrol": ("పెట్రోల్", "पेट्रोल"),
 "emergency": ("ఎమర్జెన్సీ", "इमरजेंसी"), "wedding": ("వెడ్డింగ్", "वेडिंग"), "laptop": ("ల్యాప్‌టాప్", "लैपटॉप"), "car": ("కార్", "कार"), "home": ("హోమ్", "होम"),
 "subscription": ("సబ్‌స్క్రిప్షన్", "सब्सक्रिप्शन"), "subscriptions": ("సబ్‌స్క్రిప్షన్స్", "सब्सक्रिप्शन"), "free": ("ఫ్రీ", "फ्री"), "fix": ("ఫిక్స్", "फिक्स"),
 "short": ("షార్ట్", "शॉर्ट"), "bounce": ("బౌన్స్", "बाउंस"), "remind": ("రిమైండ్", "रिमाइंड"), "reminder": ("రిమైండర్", "रिमाइंडर"), "transfer": ("ట్రాన్స్‌ఫర్", "ट्रांसफर"),
 "move": ("మూవ్", "मूव"), "pay": ("పే", "पे"), "paid": ("పెయిడ్", "पेड"), "due": ("డ్యూ", "ड्यू"), "date": ("డేట్", "डेट"), "price": ("ప్రైస్", "प्राइस"),
 "increase": ("ఇంక్రీస్", "इंक्रीज़"), "cancel": ("క్యాన్సిల్", "कैंसिल"), "stop": ("స్టాప్", "स्टॉप"), "status": ("స్టేటస్", "स्टेटस"), "score": ("స్కోర్", "स्कोर"),
 "tension": ("టెన్షన్", "टेंशन"), "weekend": ("వీకెండ్", "वीकेंड"), "shopping": ("షాపింగ్", "शॉपिंग"), "dinner": ("డిన్నర్", "डिनर"), "movie": ("మూవీ", "मूवी"),
 "electricity": ("ఎలక్ట్రిసిటీ", "इलेक्ट्रिसिटी"), "recharge": ("రీచార్జ్", "रिचार्ज"), "fees": ("ఫీజు", "फीस"), "school": ("స్కూల్", "स्कूल"), "medical": ("మెడికల్", "मेडिकल"),
 "term": ("టర్మ్", "टर्म"), "policy": ("పాలసీ", "पॉलिसी"), "premium": ("ప్రీమియం", "प्रीमियम"), "investment": ("ఇన్వెస్ట్‌మెంట్", "इन्वेस्टमेंट"), "invest": ("ఇన్వెస్ట్", "इन्वेस्ट"),
 "city": ("సిటీ", "सिटी"), "hyderabad": ("హైదరాబాద్", "हैदराबाद"), "bangalore": ("బెంగళూరు", "बैंगलोर"), "mumbai": ("ముంబై", "मुंबई"), "delhi": ("ఢిల్లీ", "दिल्ली"),
 "ok": ("ఓకే", "ओके"), "please": ("ప్లీజ్", "प्लीज़"), "next": ("నెక్స్ట్", "नेक्स्ट"), "week": ("వీక్", "वीक"), "last": ("లాస్ట్", "लास्ट"), "this": ("దిస్", "दिस"),
 "friday": ("ఫ్రైడే", "फ्राइडे"), "monday": ("మండే", "मंडे"), "sunday": ("సండే", "संडे"), "june": ("జూన్", "जून"), "august": ("ఆగస్ట్", "अगस्त"), "december": ("డిసెంబర్", "दिसंबर"),
 "k": ("వేలు", "हज़ार"), "rs": ("రూపాయలు", "रुपये"), "rupees": ("రూపాయలు", "रुपये"), "lakh": ("లక్ష", "लाख"), "lakhs": ("లక్షలు", "लाख"),
}

# casual-spelling rules: (latin, telugu consonant / vowel, devanagari)
CONS = [("ksh", "క్ష", "क्ष"), ("chh", "ఛ", "छ"), ("kh", "ఖ", "ख"), ("gh", "ఘ", "घ"), ("ch", "చ", "च"), ("jh", "ఝ", "झ"), ("th", "త", "थ"), ("dh", "ద", "ध"),
        ("ph", "ఫ", "फ"), ("bh", "భ", "भ"), ("sh", "శ", "श"), ("ny", "ఞ", "ञ"), ("k", "క", "क"), ("g", "గ", "ग"), ("c", "క", "क"), ("j", "జ", "ज"), ("t", "ట", "ट"),
        ("d", "డ", "ड"), ("n", "న", "न"), ("p", "ప", "प"), ("b", "బ", "ब"), ("m", "మ", "म"), ("y", "య", "य"), ("r", "ర", "र"), ("l", "ల", "ल"), ("v", "వ", "व"),
        ("w", "వ", "व"), ("s", "స", "स"), ("h", "హ", "ह"), ("f", "ఫ", "फ़"), ("z", "జ", "ज़"), ("q", "క", "क"), ("x", "క్స", "क्स")]
# Telugu: dental t/d are the usual casual reading inside Telugu words
TE_DENTAL = {"t": "త", "d": "ద"}
VOW = [("aa", "ఆ", "ా", "आ", "ा"), ("ee", "ఈ", "ీ", "ई", "ी"), ("ii", "ఈ", "ీ", "ई", "ी"), ("oo", "ఊ", "ూ", "ऊ", "ू"), ("uu", "ఊ", "ూ", "ऊ", "ू"),
       ("ai", "ఐ", "ై", "ऐ", "ै"), ("au", "ఔ", "ౌ", "औ", "ौ"), ("ou", "ఔ", "ౌ", "औ", "ौ"), ("a", "అ", "", "अ", ""), ("e", "ఎ", "ె", "ए", "े"),
       ("i", "ఇ", "ి", "इ", "ि"), ("o", "ఒ", "ొ", "ओ", "ो"), ("u", "ఉ", "ు", "उ", "ु")]
HAL = {"te": "్", "hi": "्"}
ANU = {"te": "ం", "hi": "ं"}

def word(w, lang):
    li = 0 if lang == "te" else 1
    out, i, prev_cons = "", 0, False
    while i < len(w):
        # nasal before a consonant → anusvara ("entha" → ఎంత, "pandrah" → पंद्रह)
        if w[i] in "nm" and i + 1 < len(w) and w[i + 1] not in "aeiouyh" + w[i] and i > 0:
            out += ANU[lang]; prev_cons = False; i += 1; continue
        c = next((x for x in CONS if w.startswith(x[0], i)), None)
        if c:
            ch = (TE_DENTAL.get(c[0], c[1]) if lang == "te" else {"t": "त", "d": "द"}.get(c[0], c[2]))
            if prev_cons: out += HAL[lang]
            out += ch; prev_cons = True; i += len(c[0]); continue
        v = next((x for x in VOW if w.startswith(x[0], i)), None)
        if v and lang == "hi" and i + len(v[0]) == len(w) and prev_cons and v[0] in ("a", "i", "u"):   # Hindi casual: "kitna", "nahi", "lu" end long
            v = next(x for x in VOW if x[0] == {"a": "aa", "i": "ee", "u": "oo"}[v[0]])
            out += v[4]; prev_cons = False; i += 1; continue
        if v:
            if prev_cons: out += v[2] if lang == "te" else v[4]
            else: out += v[1] if lang == "te" else v[3]
            prev_cons = False; i += len(v[0]); continue
        out += w[i]; prev_cons = False; i += 1
    if prev_cons and lang == "te": out += "ు" if not w.endswith(("n", "m", "l", "r")) else HAL["te"]
    return out

TE_N = ["సున్నా", "ఒకటి", "రెండు", "మూడు", "నాలుగు", "ఐదు", "ఆరు", "ఏడు", "ఎనిమిది", "తొమ్మిది", "పది", "పదకొండు", "పన్నెండు", "పదమూడు", "పద్నాలుగు", "పదిహేను",
        "పదహారు", "పదిహేడు", "పద్దెనిమిది", "పందొమ్మిది"]
TE_T = ["", "", "ఇరవై", "ముప్పై", "నలభై", "యాభై", "అరవై", "డెబ్బై", "ఎనభై", "తొంభై"]
HI_N = ("शून्य एक दो तीन चार पाँच छह सात आठ नौ दस ग्यारह बारह तेरह चौदह पंद्रह सोलह सत्रह अठारह उन्नीस बीस इक्कीस बाईस तेईस चौबीस पच्चीस छब्बीस सत्ताईस अट्ठाईस उनतीस "
        "तीस इकतीस बत्तीस तैंतीस चौंतीस पैंतीस छत्तीस सैंतीस अड़तीस उनतालीस चालीस इकतालीस बयालीस तैंतालीस चवालीस पैंतालीस छियालीस सैंतालीस अड़तालीस उनचास "
        "पचास इक्यावन बावन तिरपन चौवन पचपन छप्पन सत्तावन अट्ठावन उनसठ साठ इकसठ बासठ तिरसठ चौंसठ पैंसठ छियासठ सड़सठ अड़सठ उनहत्तर सत्तर इकहत्तर बहत्तर तिहत्तर "
        "चौहत्तर पचहत्तर छिहत्तर सतहत्तर अठहत्तर उन्यासी अस्सी इक्यासी बयासी तिरासी चौरासी पचासी छियासी सत्तासी अट्ठासी नवासी नब्बे इक्यानवे बानवे तिरानवे चौरानवे "
        "पंचानवे छियानवे सत्तानवे अट्ठानवे निन्यानवे").split()

def num(n, lang):
    if lang == "hi":
        if n < 100: return HI_N[n]
        for d, u in ((10**7, "करोड़"), (10**5, "लाख"), (1000, "हज़ार"), (100, "सौ")):
            if n >= d: return num(n // d, lang) + " " + u + ((" " + num(n % d, lang)) if n % d else "")
    if n < 20: return TE_N[n]
    if n < 100: return TE_T[n // 10] + ((" " + TE_N[n % 10]) if n % 10 else "")
    if n < 1000:
        h, r = divmod(n, 100)
        return ("నూట" if r else "వంద") if h == 1 else (num(h, lang) + (" వందల" if r else " వందలు")) + ((" " + num(r, lang)) if r else "")
    for d, one, j, a in ((10**7, "కోటి", "కోట్ల", "కోట్లు"), (10**5, "లక్ష", "లక్షల", "లక్షలు"), (1000, "వెయ్యి", "వేల", "వేలు")):
        if n >= d:
            q, r = divmod(n, d)
            return (one if q == 1 else num(q, lang) + " " + (j if r else a)) + ((" " + num(r, lang)) if r else "")

def numbers(text, lang):
    text = re.sub(r"₹\s?", "", text)
    text = re.sub(r"(\d[\d,]*)\s?k\b", lambda m: str(int(m.group(1).replace(",", "")) * 1000), text, flags=re.I)
    return re.sub(r"\d[\d,]*", lambda m: num(int(m.group(0).replace(",", "")), lang), text)

def to_script(text, lang):
    """lang: 'te' or 'hi'. Latin words become script; script text passes through; numbers become words."""
    out = []
    for tok in re.findall(r"[A-Za-z]+|[^A-Za-z]+", numbers(text, lang)):
        if tok[0].isascii() and tok[0].isalpha():
            low = tok.lower()
            out.append(LOAN[low][0 if lang == "te" else 1] if low in LOAN else word(low, lang))
        else: out.append(tok)
    return "".join(out)

if __name__ == "__main__":
    for t in ["bike EMI ki balance saripotunda?", "Goa trip ki entha save chesanu?", "ee 15,000 phone konocha?", "naaku 5 dependants unnaru",
              "SBI lo entha undi", "eeroju 2k kharchu cheyocha"]: print(to_script(t, "te"))
    for t in ["bike EMI bounce toh nahi hogi", "kitna kharch kar sakta hoon aaj", "pandrah hazaar ka phone le lu?"]: print(to_script(t, "hi"))
