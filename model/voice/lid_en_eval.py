import json, sys, collections
sys.argv = ["x", "x"]; import lid; lid.load()
EN = {k: set(json.load(open(f"lid_en_{k}.json"))) for k in ("te", "hi")}
def frac(text, s):
    w = lid.words(text); return sum(1 for x in w if x in s) / len(w) if w else 0
def feats(o):
    ct, ch = lid.coverage(o["te"], "te"), lid.coverage(o["hi"], "hi")
    eo = max(frac(o["te"], EN["te"] - lid.LEX["te"]), frac(o["hi"], EN["hi"] - lid.LEX["hi"]))   # English-only words
    ea = max(frac(o["te"], EN["te"]), frac(o["hi"], EN["hi"]))
    return ct, ch, eo, ea
def rule(o, kind, th, m):
    ct, ch, eo, ea = feats(o)
    base = "te" if ct + (0) >= ch else "hi"
    if kind == "A": return "en" if eo >= th else base
    if kind == "B": return "en" if ea - max(ct, ch) >= m else base
    if kind == "C": return "en" if eo >= th and ea - max(ct, ch) >= m else base
d = json.load(open("lid_dump.json"))
def score(kind, th, m, rows):
    ok = collections.Counter(); n = collections.Counter()
    for o in rows: n[o["kind"]] += 1; ok[o["kind"]] += rule(o, kind, th, m) == o["want"]
    return sum(ok.values()), {k: f"{ok[k]}/{n[k]}" for k in n}
best = []
for kind in "ABC":
    for th in [0.1, 0.15, 0.2, 0.25, 0.3, 0.35, 0.4] if kind != "B" else [0]:
        for m in [-0.3, -0.2, -0.1, 0, 0.1, 0.2] if kind != "A" else [0]:
            s, detail = score(kind, th, m, d); best.append((s, kind, th, m, detail))
best.sort(key=lambda x: -x[0])
for b in best[:8]: print(b)
print("current (no English):", score("A", 9, 0, d))
