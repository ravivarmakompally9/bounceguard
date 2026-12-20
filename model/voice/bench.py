"""Speech-to-text bake-off. Scores every listener on the same audio with WER and CER.
Usage: .venv-voice/bin/python -I voice/bench.py <testset> <model,model,...> [limit]
  testset: fleurs-te | fleurs-hi | mine-te | mine-hi   (mine = recordings from the phone + transcripts in voice/testsets/mine/*.txt)
Models are registered in MODELS below; each is a function audio16k -> text."""
import sys, os, re, time, json, csv, unicodedata, numpy as np, soundfile as sf
sys.path.insert(0, os.path.dirname(__file__))
HERE = os.path.dirname(__file__)

def load16(p):
    a, sr = sf.read(p, dtype="float32")
    if a.ndim > 1: a = a.mean(1)
    if sr != 16000:
        n = int(len(a) * 16000 / sr); a = np.interp(np.linspace(0, len(a) - 1, n), np.arange(len(a)), a).astype(np.float32)
    return a

def norm(t):
    t = unicodedata.normalize("NFC", t.lower()).replace("‌", "").replace("‍", "")
    t = re.sub(r"[^\w\sऀ-ॿఀ-౿]", " ", t)
    return re.sub(r"\s+", " ", t).strip()

def ed(a, b):
    d = list(range(len(b) + 1))
    for i in range(1, len(a) + 1):
        prev, d[0] = d[0], i
        for j in range(1, len(b) + 1):
            cur = d[j]; d[j] = min(d[j] + 1, d[j - 1] + 1, prev + (a[i - 1] != b[j - 1])); prev = cur
    return d[len(b)]

def testset(name, limit):
    if name.startswith("fleurs-"):
        l = {"te": "te_in", "hi": "hi_in"}[name[-2:]]; base = f"{HERE}/testsets/fleurs/{l}"
        rows = [r for r in csv.reader(open(f"{base}/dev.tsv", encoding="utf-8"), delimiter="\t", quoting=csv.QUOTE_NONE)]
        seen, out = set(), []
        for r in rows:   # one recording per sentence, spread over speakers
            if r[0] in seen or not os.path.exists(f"{base}/dev/{r[1]}"): continue
            seen.add(r[0]); out.append((f"{base}/dev/{r[1]}", r[2]))
        return out[:limit]
    if name.startswith("mine-"):
        d = f"{HERE}/testsets/mine"; lang = name[-2:]
        return [(f"{d}/{f[:-4]}.wav", open(f"{d}/{f}", encoding="utf-8").read().strip()) for f in sorted(os.listdir(d))
                if f.endswith(".txt") and f"_{lang}" in f and os.path.exists(f"{d}/{f[:-4]}.wav")][:limit]
    raise SystemExit("unknown test set " + name)

# ---- listeners ----
_cache = {}
def sherpa_run(key, make, a):
    import sherpa_onnx as so
    r = _cache.get(key) or _cache.setdefault(key, make(so))
    st = r.create_stream(); st.accept_waveform(16000, a); r.decode_stream(st); return st.result.text
def shruti(lang):
    d = f"{HERE}/dl/shruti-{lang}"
    return lambda a: sherpa_run("shruti-" + lang, lambda so: so.OfflineRecognizer.from_moonshine(preprocessor=f"{d}/preprocess.onnx", encoder=f"{d}/encode.onnx",
        uncached_decoder=f"{d}/uncached_decode.onnx", cached_decoder=f"{d}/cached_decode.onnx", tokens=f"{d}/tokens.txt", num_threads=4), a)
def nemo_ctc(path, key):
    return lambda a: sherpa_run(key, lambda so: so.OfflineRecognizer.from_nemo_ctc(model=f"{path}/model.int8.onnx", tokens=f"{path}/tokens.txt", num_threads=4), a)
MODELS = {
    "shruti-te": shruti("te"), "shruti-hi": shruti("hi"),
    "conformer-te": nemo_ctc(f"{HERE}/ready/conformer-te", "conf-te"),
}
EXTRA = f"{HERE}/bench_models.py"   # more listeners get registered here as they are added
if os.path.exists(EXTRA): exec(open(EXTRA).read())

if __name__ == "__main__":
    ts, names = sys.argv[1], sys.argv[2].split(",")
    limit = int(sys.argv[3]) if len(sys.argv) > 3 else 60
    items = testset(ts, limit)
    print(f"{ts}: {len(items)} clips")
    res = {}
    for m in names:
        we = wn = ce = cn = 0; secs = 0.0; audio = 0.0; samples = []
        for p, ref in items:
            a = load16(p); t = time.time()
            try: hyp = MODELS[m](a)
            except Exception as e: hyp = ""; print(m, "error", str(e)[:120])
            secs += time.time() - t; audio += len(a) / 16000
            r, h = norm(ref), norm(hyp)
            we += ed(r.split(), h.split()); wn += len(r.split()); ce += ed(r.replace(" ", ""), h.replace(" ", "")); cn += len(r.replace(" ", ""))
            if len(samples) < 3: samples.append((ref, hyp))
        res[m] = {"WER": round(100 * we / max(wn, 1), 1), "CER": round(100 * ce / max(cn, 1), 1), "RTF": round(secs / max(audio, 1e-6), 3)}
        print(f"{m:22s} WER {res[m]['WER']:5.1f}  CER {res[m]['CER']:5.1f}  RTF {res[m]['RTF']}")
        for r, h in samples: print(f"     ref: {r[:90]}\n     hyp: {h[:90]}")
    os.makedirs(f"{HERE}/results", exist_ok=True)
    json.dump(res, open(f"{HERE}/results/{ts}_{'_'.join(names)}.json", "w"), indent=1)
