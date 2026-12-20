"""Dumps what the Telugu and Hindi listeners write for every language-test clip (te, hi, tg, hg and now English), to tune English detection."""
import json, sys, random, collections
sys.argv = [sys.argv[0], "x"]
import lid; lid.load()
import bench, make_asr_data as m, casual_translit as ct
te, hi = bench.MODELS["conformer-te"], bench.MODELS["conformer-hi"]
sets = []
for code in ("te", "hi"):
    for p, ref in bench.testset(f"fleurs-{code}", 60): sets.append((code, code, bench.load16(p), ref))
random.seed(5)
rows = [json.loads(l) for l in open(f"{lid.HERE}/../train/data/test.jsonl", encoding="utf-8")]
for r in random.sample([r for r in rows if r["lang"] in ("te", "tg", "hi", "hg")], 120):
    lang = "te" if r["lang"] in ("te", "tg") else "hi"; x, _ = m.speak(lang, ct.to_script(r["query"], lang)); sets.append((lang, r["lang"], x, r["query"]))
for e in json.load(open(f"{lid.HERE}/testsets/en_say/index.json")):
    sets.append(("en", "en", bench.load16(f"{lid.HERE}/{e['wav']}"), e["text"]))
out = []
for want, kind, x, ref in sets:
    out.append({"want": want, "kind": kind, "ref": ref, "te": te(x), "hi": hi(x)})
json.dump(out, open(f"{lid.HERE}/lid_dump.json", "w", encoding="utf-8"), ensure_ascii=False, indent=0)
print(collections.Counter(o["kind"] for o in out))
