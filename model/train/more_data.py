"""
Round 2: extra training phrasings (new wording, not copies of the frozen test set) for the actions the model
confused most. The test file is never touched; any query that already appears in it is dropped.
Run after make_dataset.py:  .venv/bin/python train/more_data.py
"""
import json, os, random, sys
sys.path.insert(0, os.path.dirname(__file__))
import make_dataset as M

M.R = random.Random(777)     # separate stream: the original splits stay exactly as they were
HERE = os.path.dirname(__file__)
D = os.path.join(HERE, "data")

X = {
 "health_status": {
  "en": [("Is my {meter} in good shape?", {"meter": "$meter"}), ("Rate my {meter}", {"meter": "$meter"}), ("How am I doing on {meter}?", {"meter": "$meter"}),
         ("Give me my money health check", {}), ("check my financial health", {}), ("Which meter is red for me?", {})],
  "te": [("నా {meter} బాగుందా?", {"meter": "$meter"}), ("{meter} మీటర్ చూపించు", {"meter": "$meter"}), ("నా ఆర్థిక ఆరోగ్యం చెప్పు", {}), ("ఏ మీటర్ ఎరుపులో ఉంది?", {})],
  "hi": [("मेरी {meter} की हालत कैसी है?", {"meter": "$meter"}), ("{meter} मीटर दिखाओ", {"meter": "$meter"}), ("मेरी पैसों की सेहत बताओ", {}), ("कौन सा मीटर लाल है?", {})],
  "tg": [("naa {meter} meter chupinchu", {"meter": "$meter"}), ("{meter} bagunda naaku?", {"meter": "$meter"}), ("naa financial health cheppu", {}), ("e meter red lo undi?", {})],
  "hg": [("mera {meter} meter dikhao", {"meter": "$meter"}), ("{meter} ki halat kaisi hai?", {"meter": "$meter"}), ("meri financial health batao", {}), ("kaunsa meter red hai?", {})]},
 "goal_status": {
  "en": [("How far am I from my {goal} target?", {"goal": "$goal"}), ("{goal} progress please", {"goal": "$goal"}), ("Will I reach my {goal} goal in time?", {"goal": "$goal"}),
         ("What's left to save for {goal}?", {"goal": "$goal"}), ("show my goals", {})],
  "te": [("{goal} టార్గెట్ కి ఎంత దూరంలో ఉన్నాను?", {"goal": "$goal"}), ("{goal} టైంకి అవుతుందా?", {"goal": "$goal"}), ("{goal} ప్రోగ్రెస్ చూపించు", {"goal": "$goal"}),
         ("{goal} కోసం ఇప్పటివరకు ఎంత పోగైంది?", {"goal": "$goal"})],
  "hi": [("{goal} का टारगेट कितना दूर है?", {"goal": "$goal"}), ("{goal} समय पर पूरा होगा?", {"goal": "$goal"}), ("{goal} की प्रोग्रेस दिखाओ", {"goal": "$goal"}),
         ("{goal} के लिए अब तक कितना जमा हुआ?", {"goal": "$goal"})],
  "tg": [("{goal} target ki entha dooram lo unna?", {"goal": "$goal"}), ("{goal} time ki avtunda?", {"goal": "$goal"}), ("{goal} progress chupinchu", {"goal": "$goal"}),
         ("{goal} kosam ippativaraku entha jama ayindi?", {"goal": "$goal"})],
  "hg": [("{goal} target kitna door hai?", {"goal": "$goal"}), ("{goal} time pe ho jayega?", {"goal": "$goal"}), ("{goal} ki progress dikhao", {"goal": "$goal"}),
         ("{goal} ke liye ab tak kitna jama hua?", {"goal": "$goal"})]},
 "free_to_spend": {
  "en": [("What's my spending limit till payday?", {}), ("how much money is free right now", {}), ("my budget for today?", {})],
  "te": [("ఈరోజు నా బడ్జెట్ ఎంత?", {}), ("జీతం రోజు వరకు నా లిమిట్ ఎంత?", {}), ("ఫ్రీగా ఎంత డబ్బు ఉంది?", {})],
  "hi": [("आज का मेरा बजट कितना है?", {}), ("सैलरी के दिन तक मेरी लिमिट कितनी है?", {}), ("खुला पैसा कितना है?", {})],
  "tg": [("ee roju naa budget entha?", {}), ("salary roju varaku limit entha?", {}), ("kharchu ki entha free undi?", {})],
  "hg": [("aaj ka mera budget kitna hai?", {}), ("salary wale din tak limit kitni hai?", {}), ("kharche ke liye kitna free hai?", {})]},
 "bounce_status": {
  "en": [("Why did my {bill} get rejected?", {"bill": "$bill"}), ("What does a bounce cost me?", {}), ("my auto debit failed, now what", {})],
  "te": [("బౌన్స్ వల్ల ఎంత నష్టం?", {}), ("{bill} ఆటో డెబిట్ ఫెయిల్ అయింది", {"bill": "$bill"}), ("బౌన్స్ తర్వాత ఏం చేయాలి?", {})],
  "hi": [("बाउंस से कितना नुकसान हुआ?", {}), ("{bill} का ऑटो डेबिट फ़ेल हो गया", {"bill": "$bill"}), ("बाउंस के बाद क्या करना चाहिए?", {})],
  "tg": [("bounce valla entha loss?", {}), ("{bill} auto debit fail ayindi", {"bill": "$bill"}), ("bounce tarvata em cheyali?", {})],
  "hg": [("bounce se kitna nuksaan hua?", {}), ("{bill} ka auto debit fail ho gaya", {"bill": "$bill"}), ("bounce ke baad kya karna hai?", {})]},
 "salary_plan": {
  "en": [("Set aside {amt} for savings this salary", {"action": "change", "pot": "savings", "amount": "$amt"}), ("Keep {amt} in the spending pot", {"action": "change", "pot": "spending", "amount": "$amt"}),
         ("Where does my salary go?", {"action": "show"})],
  "te": [("జీతం లో {amt} సేవింగ్స్ కి వేయి", {"action": "change", "pot": "savings", "amount": "$amt"}), ("ఖర్చులకి {amt} ఉంచు", {"action": "change", "pot": "spending", "amount": "$amt"}),
         ("గోల్స్ కి {amt} కేటాయించు", {"action": "change", "pot": "goals", "amount": "$amt"}), ("జీతం ఎక్కడికి వెళ్తుందో చూపించు", {"action": "show"})],
  "hi": [("सैलरी में से {amt} बचत में डालो", {"action": "change", "pot": "savings", "amount": "$amt"}), ("खर्च के लिए {amt} रखो", {"action": "change", "pot": "spending", "amount": "$amt"}),
         ("गोल्स के लिए {amt} अलग रखो", {"action": "change", "pot": "goals", "amount": "$amt"}), ("सैलरी कहाँ जाती है दिखाओ", {"action": "show"})],
  "tg": [("salary lo {amt} savings ki veyyi", {"action": "change", "pot": "savings", "amount": "$amt"}), ("kharchulaki {amt} unchu", {"action": "change", "pot": "spending", "amount": "$amt"}),
         ("salary ekkadiki veltundo chupinchu", {"action": "show"})],
  "hg": [("salary mein se {amt} savings mein daalo", {"action": "change", "pot": "savings", "amount": "$amt"}), ("kharche ke liye {amt} rakho", {"action": "change", "pot": "spending", "amount": "$amt"}),
         ("salary kahan jaati hai dikhao", {"action": "show"})]},
 "coach": {
  "en": [("Motivate me, I'm lagging on {goal}", {"kind": "goal_behind", "goal": "$goal"}), ("Make fun of my food delivery habit", {"kind": "overspend_food", "tone": "funny"}),
         ("Praise me, I didn't overspend this week", {"kind": "saved_well", "tone": "gentle"})],
  "te": [("{goal} లో వెనుకబడ్డాను, ధైర్యం చెప్పు", {"kind": "goal_behind", "goal": "$goal"}), ("ఫుడ్ ఆర్డర్ల మీద జోక్ చేయి", {"kind": "overspend_food", "tone": "funny"})],
  "hi": [("{goal} में पिछड़ गया हूँ, हौसला दो", {"kind": "goal_behind", "goal": "$goal"}), ("खाने के ऑर्डर पर मज़ाक उड़ाओ", {"kind": "overspend_food", "tone": "funny"})],
  "tg": [("{goal} lo late ayyanu, dhairyam cheppu", {"kind": "goal_behind", "goal": "$goal"}), ("food orders meeda joke cheyyi", {"kind": "overspend_food", "tone": "funny"})],
  "hg": [("{goal} mein late ho gaya, himmat do", {"kind": "goal_behind", "goal": "$goal"}), ("food orders pe mazaak udao", {"kind": "overspend_food", "tone": "funny"})]},
 "explain": {
  "en": [("What's behind {x}?", {"item": "$x"}), ("Help me understand {x}", {"item": "$x"})],
  "te": [("{x} అర్థం కాలేదు", {"item": "$x"}), ("{x} వెనుక కారణం ఏంటి?", {"item": "$x"})],
  "hi": [("{x} समझ नहीं आया", {"item": "$x"}), ("{x} के पीछे वजह क्या है?", {"item": "$x"})],
  "tg": [("{x} artham kaledu", {"item": "$x"}), ("{x} venaka reason enti?", {"item": "$x"})],
  "hg": [("{x} samajh nahi aaya", {"item": "$x"}), ("{x} ke peeche wajah kya hai?", {"item": "$x"})]},
 "check_bill": {
  "en": [("Can the {bill} be paid without trouble?", {"bill": "$bill"}), ("enough balance for {bill}?", {"bill": "$bill"})],
  "te": [("{bill} కి అకౌంట్ లో సరిపడా ఉందా?", {"bill": "$bill"}), ("{bill} సమయానికి కట్ అవుతుందా?", {"bill": "$bill"})],
  "hi": [("{bill} के लिए खाते में पूरा पैसा है?", {"bill": "$bill"}), ("{bill} टाइम पर कटेगी?", {"bill": "$bill"})],
  "tg": [("{bill} ki account lo saripada undaa?", {"bill": "$bill"}), ("{bill} time ki cut avtunda?", {"bill": "$bill"})],
  "hg": [("{bill} ke liye account mein poora paisa hai?", {"bill": "$bill"}), ("{bill} time pe katega?", {"bill": "$bill"})]},
 "set_profile": {
  "en": [("I put money in mutual funds every month", {"invests_monthly": True}), ("I don't have term cover", {"term_ins": False})],
  "te": [("నేను ప్రతి నెల మ్యూచువల్ ఫండ్ లో వేస్తాను", {"invests_monthly": True}), ("నాకు టర్మ్ ఇన్సూరెన్స్ లేదు", {"term_ins": False})],
  "hi": [("मैं हर महीने म्यूचुअल फ़ंड में डालता हूँ", {"invests_monthly": True}), ("मेरे पास टर्म इंश्योरेंस नहीं है", {"term_ins": False})],
  "tg": [("nenu monthly mutual fund lo vestanu", {"invests_monthly": True}), ("naaku term insurance ledu", {"term_ins": False})],
  "hg": [("main monthly mutual fund mein daalta hoon", {"invests_monthly": True}), ("mere paas health insurance hai", {"health_ins": True})]},
 "list_bills": {
  "en": [("What's due next?", {}), ("Show this week's payments", {"period": "week"})],
  "te": [("తర్వాత ఏ బిల్లులు రావాలి?", {}), ("ఈ వారం చెల్లింపులు చూపించు", {"period": "week"})],
  "hi": [("आगे कौन से बिल आने वाले हैं?", {}), ("इस हफ़्ते के पेमेंट दिखाओ", {"period": "week"})],
  "tg": [("next ye bills unnayi?", {}), ("ee week payments chupinchu", {"period": "week"})],
  "hg": [("aage kaunse bills hain?", {}), ("is week ke payments dikhao", {"period": "week"})]},
 "add_reminder": {
  "en": [("Ping me tomorrow to stop Netflix", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("Alert me before my card bill is due", {"trigger": "before_bill", "text": "card bill"})],
  "te": [("రేపు Netflix ఆపమని చెప్పు", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("కార్డ్ బిల్ డ్యూ కి ముందు అలర్ట్ పెట్టు", {"trigger": "before_bill", "text": "card bill"})],
  "hi": [("कल Netflix बंद करने का रिमाइंडर", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("कार्ड बिल ड्यू से पहले अलर्ट लगाओ", {"trigger": "before_bill", "text": "card bill"})],
  "tg": [("repu Netflix aapamani reminder pettu", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("card bill due mundu alert pettu", {"trigger": "before_bill", "text": "card bill"})],
  "hg": [("kal Netflix band karne ka reminder lagao", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("card bill due se pehle alert lagao", {"trigger": "before_bill", "text": "card bill"})]},
 "clarify": {
  "en": [("um", {"options": ["free_to_spend", "check_bill", "goal_status"]}), ("tell me", {"options": ["free_to_spend", "check_bill", "goal_status"]})],
  "te": [("చెప్పు", {"options": ["free_to_spend", "check_bill", "goal_status"]})],
  "hi": [("बताओ", {"options": ["free_to_spend", "check_bill", "goal_status"]})],
  "tg": [("cheppu", {"options": ["free_to_spend", "check_bill", "goal_status"]})],
  "hg": [("batao", {"options": ["free_to_spend", "check_bill", "goal_status"]})]},
}

def main():
    test_q = {json.loads(l)["query"].strip().lower() for l in open(os.path.join(D, "test.jsonl"), encoding="utf-8")}
    train = [json.loads(l) for l in open(os.path.join(D, "train.jsonl"), encoding="utf-8")]
    val = [json.loads(l) for l in open(os.path.join(D, "val.jsonl"), encoding="utf-8")]
    have = {r["query"].strip().lower() for r in train + val}
    added = 0
    for func, by_lang in X.items():
        for lang, temps in by_lang.items():
            for text, args in temps:
                for _ in range(6):
                    q, a = M.fill(func, lang, text, args)
                    k = q.strip().lower()
                    if k in test_q or k in have: continue
                    have.add(k)
                    row = {"func": func, "lang": lang, "kind": "voice2", "query": q, "call": {"name": func, "arguments": a}}
                    (val if M.R.random() < 0.08 else train).append(row); added += 1
    M.R.shuffle(train)
    for name, rows in (("train", train), ("val", val)):
        with open(os.path.join(D, f"{name}2.jsonl"), "w", encoding="utf-8") as f:
            for r in rows: f.write(json.dumps(r, ensure_ascii=False) + "\n")
    print("added", added, "train2", len(train), "val2", len(val))

if __name__ == "__main__":
    main()
