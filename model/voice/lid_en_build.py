"""English heard by the Telugu/Hindi listeners: builds lid_en_te.json / lid_en_hi.json from English TRAINING clips (not the test clips)."""
import json, collections, sys
sys.argv = ["x", "x"]
import lid, bench; lid.load()
te, hi = bench.MODELS["conformer-te"], bench.MODELS["conformer-hi"]
idx = json.load(open("testsets/en_say_train/index.json"))
c = {"te": collections.Counter(), "hi": collections.Counter()}; texts = []
for e in idx:
    x = bench.load16(e["wav"]); t, h = te(x), hi(x); texts.append({"ref": e["text"], "te": t, "hi": h})
    c["te"].update(lid.words(t)); c["hi"].update(lid.words(h))
json.dump(texts, open("lid_en_train_dump.json", "w", encoding="utf-8"), ensure_ascii=False, indent=0)
for k in c:
    words = sorted(w for w, n in c[k].items() if n >= 1)
    json.dump(words, open(f"lid_en_{k}.json", "w", encoding="utf-8"), ensure_ascii=False)
    print(k, len(words), "also in native list:", sum(1 for w in words if w in lid.LEX[k]))
