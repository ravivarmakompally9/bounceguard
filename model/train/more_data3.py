"""
Round 3: new phrasings for round 2's remaining confusions, plus short one-fact profile answers ("nenu 27").
Never copies the frozen test set (exact matches are dropped; the file is md5-checked by the caller).
Run after more_data.py:  .venv/bin/python train/more_data3.py  -> data/train3.jsonl, data/val3.jsonl
"""
import json, os, random, sys
sys.path.insert(0, os.path.dirname(__file__))
import make_dataset as M

M.R = random.Random(31337)
D = os.path.join(os.path.dirname(__file__), "data")

X = {
 # "is my <meter> ok" is money health; "money for the <bill>" is check_bill
 "health_status": {
  "en": [("Is my {meter} at a safe level?", {"meter": "$meter"}), ("Am I doing fine on {meter}?", {"meter": "$meter"}), ("Check my {meter} health", {"meter": "$meter"}),
         ("Do I have enough {meter} for my age?", {"meter": "$meter"})],
  "te": [("నా {meter} సరైన స్థాయిలో ఉందా?", {"meter": "$meter"}), ("నా వయసుకి {meter} సరిపోతుందా?", {"meter": "$meter"}), ("{meter} మీటర్ ఏ రంగులో ఉంది?", {"meter": "$meter"})],
  "hi": [("मेरा {meter} सही स्तर पर है?", {"meter": "$meter"}), ("मेरी उम्र के हिसाब से {meter} काफ़ी है?", {"meter": "$meter"}), ("{meter} मीटर किस रंग में है?", {"meter": "$meter"})],
  "tg": [("naa {meter} sariga undaa?", {"meter": "$meter"}), ("naa vayasuki {meter} saripotunda?", {"meter": "$meter"}), ("{meter} meter e color lo undi?", {"meter": "$meter"})],
  "hg": [("mera {meter} sahi level pe hai?", {"meter": "$meter"}), ("meri age ke hisaab se {meter} kaafi hai?", {"meter": "$meter"}), ("{meter} meter kis color mein hai?", {"meter": "$meter"})]},
 "check_bill": {
  "en": [("Is there money in the account for the {bill} debit?", {"bill": "$bill"}), ("Can my account cover the {bill} this time?", {"bill": "$bill"})],
  "te": [("{bill} డెబిట్ కి అకౌంట్ లో డబ్బు ఉందా?", {"bill": "$bill"}), ("ఈసారి {bill} కట్ అవ్వడానికి సరిపడా ఉందా?", {"bill": "$bill"})],
  "hi": [("{bill} कटने के लिए खाते में पैसा है?", {"bill": "$bill"}), ("इस बार {bill} के लिए बैलेंस पूरा है?", {"bill": "$bill"})],
  "tg": [("{bill} debit ki account lo dabbu undaa?", {"bill": "$bill"}), ("ee sari {bill} cut avvadaniki saripada undaa?", {"bill": "$bill"})],
  "hg": [("{bill} katne ke liye account mein paisa hai?", {"bill": "$bill"}), ("is baar {bill} ke liye balance poora hai?", {"bill": "$bill"}),
         ("{bill} ki payment ke liye paisa bacha hai?", {"bill": "$bill"})]},
 "goal_status": {
  "en": [("{goal} savings update", {"goal": "$goal"}), ("How much is in my {goal} fund?", {"goal": "$goal"}), ("{goal} goal progress?", {"goal": "$goal"}),
         ("Tell me where my {goal} savings stand", {"goal": "$goal"})],
  "te": [("{goal} సేవింగ్స్ అప్‌డేట్ చెప్పు", {"goal": "$goal"}), ("{goal} ఫండ్ లో ఎంత ఉంది?", {"goal": "$goal"})],
  "hi": [("{goal} बचत का अपडेट दो", {"goal": "$goal"}), ("{goal} फ़ंड में कितना है?", {"goal": "$goal"})],
  "tg": [("{goal} savings update cheppu", {"goal": "$goal"}), ("{goal} fund lo entha undi?", {"goal": "$goal"})],
  "hg": [("{goal} savings ka update do", {"goal": "$goal"}), ("{goal} fund mein kitna hai?", {"goal": "$goal"})]},
 "coach": {
  "en": [("I'm falling behind on {goal}, motivate me", {"kind": "goal_behind", "goal": "$goal"}), ("Hype me up for salary day", {"kind": "salary_day"})],
  "te": [("{goal} లో వెనకబడుతున్నా, ప్రోత్సహించు", {"kind": "goal_behind", "goal": "$goal"}), ("జీతం రోజు కోసం ఉత్సాహం ఇవ్వు", {"kind": "salary_day"})],
  "hi": [("{goal} में पिछड़ रहा हूँ, जोश दिलाओ", {"kind": "goal_behind", "goal": "$goal"}), ("सैलरी डे के लिए जोश भरो", {"kind": "salary_day"})],
  "tg": [("{goal} lo venakabadutunna, josh ivvu", {"kind": "goal_behind", "goal": "$goal"}), ("salary day ki josh ivvu", {"kind": "salary_day"})],
  "hg": [("{goal} mein peeche chal raha hoon, josh do", {"kind": "goal_behind", "goal": "$goal"}), ("salary day ke liye josh bharo", {"kind": "salary_day"})]},
 "log_cash": {
  "en": [("{thing} {amt} cash", {"amount": "$amt", "category": "$thing"}), ("note {amt} paid in cash for {thing}", {"amount": "$amt", "category": "$thing"})],
  "te": [("{thing} కోసం క్యాష్ {amt}", {"amount": "$amt", "category": "$thing"}), ("నగదు {amt} {thing} కి", {"amount": "$amt", "category": "$thing"})],
  "hi": [("नकद में {thing} के {amt}", {"amount": "$amt", "category": "$thing"}), ("{thing} का कैश खर्च {amt}", {"amount": "$amt", "category": "$thing"}),
         ("कैश दिया {thing} को {amt}", {"amount": "$amt", "category": "$thing"})],
  "tg": [("{thing} kosam cash {amt}", {"amount": "$amt", "category": "$thing"}), ("cash ga {amt} {thing} ki", {"amount": "$amt", "category": "$thing"})],
  "hg": [("nakad mein {thing} ke {amt}", {"amount": "$amt", "category": "$thing"}), ("{thing} ka cash kharcha {amt}", {"amount": "$amt", "category": "$thing"})]},
 "explain": {
  "en": [("Talk me through {x}", {"item": "$x"}), ("What does {x} mean for me?", {"item": "$x"})],
  "te": [("{x} గురించి వివరించు", {"item": "$x"}), ("{x} అంటే ఏమిటి నాకు?", {"item": "$x"})],
  "hi": [("{x} के बारे में बताओ", {"item": "$x"}), ("{x} का मतलब क्या है?", {"item": "$x"})],
  "tg": [("{x} gurinchi vivarinchu", {"item": "$x"}), ("{x} ante enti naaku?", {"item": "$x"}), ("{x} detail ga cheppu", {"item": "$x"})],
  "hg": [("{x} ke baare mein batao", {"item": "$x"}), ("{x} ka matlab kya hai?", {"item": "$x"}), ("{x} detail mein samjhana", {"item": "$x"})]},
 "bounce_status": {
  "en": [("What did the bounce charge come to?", {}), ("total penalty for the bounced EMI?", {})],
  "te": [("బౌన్స్ వల్ల ఎంత ఫైన్ పడింది?", {}), ("బౌన్స్ పెనాల్టీ మొత్తం ఎంత?", {})],
  "hi": [("बाउंस पर कितना जुर्माना लगा?", {}), ("बाउंस की पूरी पेनल्टी कितनी है?", {})],
  "tg": [("bounce valla entha fine padindi?", {}), ("bounce penalty total entha?", {})],
  "hg": [("bounce pe kitna jurmana laga?", {}), ("bounce ki poori penalty kitni hai?", {})]},
 "free_to_spend": {
  "en": [("How much is safe to spend before payday?", {}), ("spare money till salary?", {})],
  "te": [("జీతం ముందు ఎంత ఖర్చు సేఫ్?", {})], "hi": [("सैलरी से पहले कितना खर्च सेफ़ है?", {})],
  "tg": [("salary mundu entha kharchu safe?", {})], "hg": [("salary se pehle kitna kharch safe hai?", {}), ("kitna paisa udaana safe hai?", {})]},
 "list_bills": {
  "en": [("Show my bills coming up", {})], "te": [("రాబోయే బిల్లులు చెప్పు", {})], "hi": [("आगे के बिल बताओ", {})],
  "tg": [("raboye bills cheppu", {})], "hg": [("aage ke payments ki list do", {}), ("kaunse payments aane wale hain", {})]},
 "add_reminder": {
  "en": [("Remind me tomorrow to stop the Netflix plan", {"trigger": "tomorrow", "text": "cancel Netflix"})],
  "te": [("రేపు Netflix ఆపడం గుర్తు చేయి", {"trigger": "tomorrow", "text": "cancel Netflix"})],
  "hi": [("कल Netflix बंद करना याद दिलाना", {"trigger": "tomorrow", "text": "cancel Netflix"})],
  "tg": [("repu Netflix aapadam gurthu cheyyi", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("repu netflix cancel cheyyali, remind cheyyi", {"trigger": "tomorrow", "text": "cancel Netflix"})],
  "hg": [("kal Netflix band karna yaad dilana", {"trigger": "tomorrow", "text": "cancel Netflix"}), ("kal netflix cancel karna hai, reminder do", {"trigger": "tomorrow", "text": "cancel Netflix"})]},
 # short one-fact answers (each onboarding question asks only one thing)
 "set_profile": {
  "en": [("I'm {age}", {"age": "$age"}), ("{age} years old", {"age": "$age"}), ("I live in {city}", {"city": "$city"}), ("I'm self-employed", {"job": "self_employed"}),
         ("I'm a student", {"job": "student"}), ("Nobody depends on me", {"dependants": 0}), ("{n} people at home depend on me", {"dependants": "$n"}),
         ("Yes, I invest monthly", {"invests_monthly": True}), ("I don't invest", {"invests_monthly": False}), ("Gentle please", {"tone": "gentle"})],
  "te": [("నాకు {age} ఏళ్ళు", {"age": "$age"}), ("నేను {city} లో ఉంటాను", {"city": "$city"}), ("నేను జీతం ఉద్యోగి", {"job": "salaried"}), ("నా మీద ఎవరూ ఆధారపడలేదు", {"dependants": 0}),
         ("అవును, ప్రతి నెల పెట్టుబడి పెడతాను", {"invests_monthly": True}), ("నేను పెట్టుబడి పెట్టను", {"invests_monthly": False}), ("కఠినంగా చెప్పు", {"tone": "strict"})],
  "hi": [("मेरी उम्र {age} है", {"age": "$age"}), ("मैं {city} में रहता हूँ", {"city": "$city"}), ("मैं नौकरी करता हूँ", {"job": "salaried"}), ("मुझ पर कोई निर्भर नहीं है", {"dependants": 0}),
         ("हाँ, हर महीने निवेश करता हूँ", {"invests_monthly": True}), ("मैं निवेश नहीं करता", {"invests_monthly": False}), ("मज़ेदार तरीके से बात करो", {"tone": "funny"})],
  "tg": [("nenu {age}", {"age": "$age"}), ("naa vayasu {age}", {"age": "$age"}), ("{city} lo untanu", {"city": "$city"}), ("nenu salaried", {"job": "salaried"}), ("evaru depend avvaru", {"dependants": 0}),
         ("monthly SIP lo vestanu", {"invests_monthly": True}), ("nenu invest cheyyanu", {"invests_monthly": False}), ("gentle ga cheppu", {"tone": "gentle"})],
  "hg": [("meri age {age} hai", {"age": "$age"}), ("main {age} ka hoon", {"age": "$age"}), ("{city} mein rehta hoon", {"city": "$city"}), ("main freelancer hoon", {"job": "self_employed"}),
         ("koi depend nahi hai", {"dependants": 0}), ("haan har mahine SIP mein daalta hoon", {"invests_monthly": True}), ("invest nahi karta", {"invests_monthly": False}), ("funny style mein bolo", {"tone": "funny"})]},
}

def main():
    test_q = {json.loads(l)["query"].strip().lower() for l in open(os.path.join(D, "test.jsonl"), encoding="utf-8")}
    train = [json.loads(l) for l in open(os.path.join(D, "train2.jsonl"), encoding="utf-8")]
    val = [json.loads(l) for l in open(os.path.join(D, "val2.jsonl"), encoding="utf-8")]
    have = {r["query"].strip().lower() for r in train + val}
    added = 0
    for func, by_lang in X.items():
        for lang, temps in by_lang.items():
            for text, args in temps:
                for _ in range(5):
                    q, a = M.fill(func, lang, text, args)
                    k = q.strip().lower()
                    if k in test_q or k in have: continue
                    have.add(k)
                    row = {"func": func, "lang": lang, "kind": "voice3", "query": q, "call": {"name": func, "arguments": a}}
                    (val if M.R.random() < 0.08 else train).append(row); added += 1
    M.R.shuffle(train)
    for name, rows in (("train3", train), ("val3", val)):
        with open(os.path.join(D, f"{name}.jsonl"), "w", encoding="utf-8") as f:
            for r in rows: f.write(json.dumps(r, ensure_ascii=False) + "\n")
    print("added", added, "train3", len(train), "val3", len(val))

if __name__ == "__main__":
    main()
