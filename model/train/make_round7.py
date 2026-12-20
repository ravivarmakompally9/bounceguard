"""Round 7 data. Starts from r3 (bundled). Recipe (lessons from r4-r6):
- every clean train3 question twice (r3's knowledge must stay) + one extra copy of the rare actions;
- the spoken train3 transcripts (TTS -> IndicConformer -> HeardText), garbled ones included (the real app hears those), capped
  per action x language so no action's prior shifts too far;
- NEW: targeted spoken clips (voice/make_targeted_asr.py) for the actions r6 broke (salary_plan pots, coach/motivate) and the top
  spoken confusions (health/bill/spend/cash/bounce).
Validation for checkpoint choice: val3 clean + val3 spoken (design_val3_spoken), never the test sets."""
import json, random, collections, os
random.seed(77)
D = os.path.join(os.path.dirname(__file__), "data"); V = os.path.join(os.path.dirname(__file__), "..", "voice", "asr_data")
def rows(p): return [json.loads(l) for l in open(p, encoding="utf-8") if l.strip()]
clean = rows(f"{D}/train3.jsonl")
RARE = {"coach", "salary_plan", "health_status", "add_reminder", "list_bills", "clarify", "what_if", "free_to_spend", "bounce_status"}
def spoken(asr, cleaned, cap):
    out, per = [], collections.Counter()
    lines = open(cleaned, encoding="utf-8").read().split("\n")
    rs = rows(asr); random.shuffle(idx := list(range(len(rs))))
    for i in idx:
        r, q = rs[i], lines[i].strip() if i < len(lines) else ""
        if not q or len(q) < 4: continue
        k = (r["func"], r["lang"])
        if per[k] >= cap: continue
        per[k] += 1
        out.append({"func": r["func"], "lang": r["lang"], "kind": "asr", "query": q, "call": r["call"]})
    return out
sp = spoken(f"{V}/train3.asr.jsonl", f"{V}/train3.clean.txt", 80)
tg = spoken(f"{V}/train7_targeted.asr.jsonl", f"{V}/train7_targeted.clean.txt", 200)
train = clean * 2 + [r for r in clean if r["func"] in RARE] + sp + tg
random.shuffle(train)
val = rows(f"{D}/val3.jsonl") + rows(f"{D}/design_val3_spoken.jsonl")
for name, data in (("train7", train), ("val7", val)):
    with open(f"{D}/{name}.jsonl", "w", encoding="utf-8") as f:
        for r in data: f.write(json.dumps(r, ensure_ascii=False) + "\n")
print("train7", len(train), "clean", len(clean) * 2, "rare+", len([r for r in clean if r["func"] in RARE]), "spoken", len(sp), "targeted", len(tg), "| val7", len(val))
print("targeted by action", collections.Counter(r["func"] for r in tg))
