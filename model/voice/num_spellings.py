"""How the Telugu and Hindi listeners write spoken English number words (fifteen → ఫిఫ్టీన్ / फिफ्टीन)."""
import subprocess, json, collections, bench
te, hi = bench.MODELS["conformer-te"], bench.MODELS["conformer-hi"]
W = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen twenty thirty forty fifty sixty seventy eighty ninety hundred thousand lakh crore".split()
out = collections.defaultdict(lambda: {"te": collections.Counter(), "hi": collections.Counter()})
for w in W:
    for v in ("Aman", "Rishi", "Tara"):
        for carrier in ("{w}", "{w} rupees"):
            f = f"testsets/en_nums/{w}_{v}_{len(carrier)}.wav"
            subprocess.run(["say", "-v", v, "-o", f, "--data-format=LEI16@16000", carrier.format(w=w)], check=True)
            x = bench.load16(f)
            for k, fn in (("te", te), ("hi", hi)):
                t = fn(x).split()
                if t: out[w][k][t[0]] += 1
json.dump({w: {k: dict(c) for k, c in d.items()} for w, d in out.items()}, open("num_spellings.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
for w, d in out.items(): print(w, dict(d["te"]), dict(d["hi"]))
