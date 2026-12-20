"""Round 7: extra spoken (TTS -> IndicConformer) versions of TRAINING questions for the actions the Money Brain confuses most
on speech (salary_plan pots, coach/motivate, health, bounce, bill vs spend vs cash). New seed => new voices/speeds/noise.
Usage: .venv-voice/bin/python voice/make_targeted_asr.py <out.jsonl>"""
import sys, os, json, random, time
sys.path.insert(0, os.path.dirname(__file__))
import make_asr_data as m, casual_translit as ct
random.seed(1107); m.random.seed(1107); m.rng = m.np.random.default_rng(1107)
FUNCS = {"salary_plan": 3, "coach": 3, "health_status": 2, "bounce_status": 2, "check_bill": 1, "log_cash": 1, "check_spend": 1, "explain": 1, "what_if": 1, "list_bills": 1}
out = sys.argv[1]
rows = [json.loads(l) for l in open(f"{m.HERE}/../train/data/train3.jsonl", encoding="utf-8")]
rows = [r for r in rows if r.get("lang") in ("te", "tg", "hi", "hg") and r["func"] in FUNCS]
t0, n = time.time(), 0
with open(out, "w", encoding="utf-8") as f:
    for r in rows:
        lang = "te" if r["lang"] in ("te", "tg") else "hi"
        text = ct.to_script(r["query"], lang)
        for _ in range(FUNCS[r["func"]]):
            x, voice = m.speak(lang, text)
            if x is None: continue
            heard = m.hear(lang, x)
            f.write(json.dumps({**r, "kind": "asr", "spoken": text, "voice": voice, "heard": heard}, ensure_ascii=False) + "\n"); n += 1
            if n % 100 == 0: print(f"{n} clips, {time.time() - t0:.0f}s: {r['query']} -> {heard}", flush=True)
print(f"done: {n} clips in {time.time() - t0:.0f}s -> {out}")
