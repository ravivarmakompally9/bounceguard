"""Spoken-language detection by "which listener heard real words". Builds te/hi/en word lists and measures accuracy.
Usage: .venv-voice/bin/python -I voice/lid.py build | eval"""
import sys, os, json, re, csv, collections
sys.path.insert(0, os.path.dirname(__file__)); HERE = os.path.dirname(__file__)
def words(t): return [w for w in re.split(r"[^\wऀ-ॿఀ-౿]+", t.lower().replace("‌", "")) if w and not w.isdigit()]
def build():
    import casual_translit as ct
    lex = {"te": collections.Counter(), "hi": collections.Counter(), "en": collections.Counter()}
    for l, code in (("te_in", "te"), ("hi_in", "hi")):   # FLEURS dev transcripts (not the clips we test on: those are the first 60 sentences)
        rows = list(csv.reader(open(f"{HERE}/testsets/fleurs/{l}/dev.tsv", encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE))
        for r in rows[200:]: lex[code].update(words(r[2]))
        tr = f"{HERE}/testsets/fleurs/{l}/train.tsv"   # training transcripts (text only), a much bigger vocabulary
        if os.path.exists(tr):
            for r in csv.reader(open(tr, encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE): lex[code].update(words(r[2]))
    for split in ("train", "train2", "train3"):
        for line in open(f"{HERE}/../train/data/{split}.jsonl", encoding="utf-8"):
            r = json.loads(line); q = r["query"]
            if r["lang"] in ("te", "tg"): lex["te"].update(words(ct.to_script(q, "te")))
            elif r["lang"] in ("hi", "hg"): lex["hi"].update(words(ct.to_script(q, "hi")))
            elif r["lang"] == "en": lex["en"].update(words(q))
    for line in open(f"{HERE}/asr_data/train3.asr.jsonl", encoding="utf-8"):   # what the listener really writes (training clips only)
        r = json.loads(line); lex["te" if r["lang"] in ("te", "tg") else "hi"].update(words(r["heard"]))
    common_en = "i me my you your the a an is are am was be can could should will would do does did what how much many when why where which who to for of in on at by with from and or not no yes this that it today tomorrow money spend spent save saved left pay paid bill bills balance account salary rent emi loan card credit bank goal trip phone buy afford enough short safe free month week day plan remind me please tell show check move transfer".split()
    lex["en"].update(common_en)
    for k in lex: json.dump(sorted(w for w, c in lex[k].items()), open(f"{HERE}/lid_{k}.json", "w", encoding="utf-8"), ensure_ascii=False)
    print({k: len(v) for k, v in lex.items()})
LEX = {}
def load():
    for k in ("te", "hi", "en"): LEX[k] = set(json.load(open(f"{HERE}/lid_{k}.json", encoding="utf-8")))
LOANS = None
def loans():
    global LOANS
    if LOANS is None:
        import casual_translit as ct
        LOANS = set()
        for en, (te, hi) in ct.LOAN.items(): LOANS.update(words(te)); LOANS.update(words(hi)); LOANS.add(en)
    return LOANS
def coverage(text, lang):
    w = words(text)
    if not w: return 0.0
    return sum(1 for x in w if x in LEX[lang]) / len(w)
def pick(te_text, hi_text, en_text=None):
    s = {"te": coverage(te_text, "te"), "hi": coverage(hi_text, "hi")}
    if en_text: s["en"] = coverage(en_text, "en") - 0.15   # English must clearly win (Google also writes Hinglish in English letters)
    return max(s, key=s.get), s
if __name__ == "__main__":
    if sys.argv[1] == "build": build(); sys.exit()
    load(); import bench
    te, hi = bench.MODELS["conformer-te"], bench.MODELS["conformer-hi"]
    import numpy as np
    sets = []
    for f in ("test.asr.jsonl",):   # spoken test questions: re-transcribe the same audio is not stored, so re-speak via the generator
        pass
    # FLEURS clips the word lists did not see (first 60 sentences)
    for code in ("te", "hi"):
        for p, ref in bench.testset(f"fleurs-{code}", 60): sets.append((code, bench.load16(p)))
    # spoken money questions in an unseen voice: Telugu (rasa13) + Hindi (supertonic, from the generator)
    import make_asr_data as m, casual_translit as ct, random
    random.seed(5)
    rows = [json.loads(l) for l in open(f"{HERE}/../train/data/test.jsonl", encoding="utf-8")]
    for r in random.sample([r for r in rows if r["lang"] in ("te", "tg", "hi", "hg")], 120):
        lang = "te" if r["lang"] in ("te", "tg") else "hi"; x, _ = m.speak(lang, ct.to_script(r["query"], lang)); sets.append((lang + ":" + r["lang"], x))
    ok = collections.Counter(); n = collections.Counter(); wrong = []
    for want, x in sets:
        got, s = pick(te(x), hi(x)); key = want.split(":")[-1]
        n[key] += 1; ok[key] += got == want[:2]
        if got != want[:2] and len(wrong) < 6: wrong.append((want, got, {k: round(v, 2) for k, v in s.items()}))
    print({k: f"{ok[k]}/{n[k]}" for k in n}, "overall", f"{sum(ok.values())}/{sum(n.values())}")
    for w in wrong: print("  miss", w)
