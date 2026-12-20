"""Noisy-listening training data for the Money Brain (round 4).
Each Telugu / Tenglish / Hindi / Hinglish question is spoken by a varied offline voice (speed, loudness, background noise),
then transcribed by IndicConformer, the listener the app uses. Output rows keep the original label, so the model learns
to map what the listener really writes to the right function call.
Usage: .venv-voice/bin/python -I voice/make_asr_data.py <split: train3|val3|test> <out.jsonl>"""
import sys, os, json, random, time, numpy as np
sys.path.insert(0, os.path.dirname(__file__))
import sherpa_onnx as so, casual_translit as ct
HERE = os.path.dirname(__file__); random.seed(7); rng = np.random.default_rng(7)
ESPEAK = f"{HERE}/dl/vits-piper-hi_IN-rohan-medium-int8/espeak-ng-data"
def piper(model, tokens):
    return so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(vits=so.OfflineTtsVitsModelConfig(model=model, tokens=tokens, data_dir=ESPEAK), num_threads=6)))
R = f"{HERE}/ready"
TE = [("padmavathi", piper(f"{R}/piper-te-padmavathi/model.int8.onnx", f"{R}/piper-te-padmavathi/tokens.txt"), 1),
      ("venkatesh", piper(f"{R}/piper-te-venkatesh/model.onnx", f"{R}/piper-te-venkatesh/tokens.txt"), 1)]
RO = f"{HERE}/dl/vits-piper-hi_IN-rohan-medium-int8"
HI = [("rohan", piper(f"{RO}/hi_IN-rohan-medium.onnx", f"{RO}/tokens.txt"), 1)]
ST = f"{HERE}/dl/sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
SUPER = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(supertonic=so.OfflineTtsSupertonicModelConfig(
    duration_predictor=f"{ST}/duration_predictor.int8.onnx", text_encoder=f"{ST}/text_encoder.int8.onnx", vector_estimator=f"{ST}/vector_estimator.int8.onnx",
    vocoder=f"{ST}/vocoder.int8.onnx", tts_json=f"{ST}/tts.json", unicode_indexer=f"{ST}/unicode_indexer.bin", voice_style=f"{ST}/voice.bin"), num_threads=6)))
def conformer(l):
    return so.OfflineRecognizer.from_nemo_ctc(model=f"{R}/conformer-{l}/model.int8.onnx", tokens=f"{R}/conformer-{l}/tokens.txt", num_threads=6)
STT = {"te": conformer("te"), "hi": conformer("hi")}

def speak(lang, text):
    if lang == "hi" and random.random() < 0.35:
        g = so.GenerationConfig(); g.sid = random.randrange(10); g.speed = random.uniform(0.9, 1.15); g.extra = {"lang": "hi"}
        a = SUPER.generate(text, g); voice = f"supertonic{g.sid}"
    else:
        name, t, n = random.choice(TE if lang == "te" else HI)
        sid = random.randrange(n); a = t.generate(text, sid=sid, speed=random.uniform(0.85, 1.15)); voice = f"{name}{sid if n > 1 else ''}"
    x = np.array(a.samples, dtype=np.float32); sr = a.sample_rate
    if len(x) == 0: return None, voice
    x = np.interp(np.linspace(0, len(x) - 1, int(len(x) * 16000 / sr)), np.arange(len(x)), x).astype(np.float32)
    # a phone in a room: random loudness, a little background noise (15–35 dB SNR), short silences around the words
    x *= random.uniform(0.3, 1.0)
    p = float(np.mean(x ** 2)) + 1e-9
    snr = random.uniform(15, 35)
    noise = rng.standard_normal(len(x)).astype(np.float32)
    if random.random() < 0.5: noise = np.convolve(noise, np.ones(8) / 8, mode="same")   # duller, fan-like noise
    x = x + noise * np.sqrt(p / (10 ** (snr / 10)) / (np.mean(noise ** 2) + 1e-9))
    pad = lambda: np.zeros(int(16000 * random.uniform(0.1, 0.5)), np.float32)
    return np.concatenate([pad(), x, pad()]), voice

def hear(lang, x):
    st = STT[lang].create_stream(); st.accept_waveform(16000, x); STT[lang].decode_stream(st); return st.result.text.strip()

if __name__ == "__main__":
    split, out = sys.argv[1], sys.argv[2]
    rows = [json.loads(l) for l in open(f"{HERE}/../train/data/{split}.jsonl", encoding="utf-8")]
    rows = [r for r in rows if r.get("lang") in ("te", "tg", "hi", "hg")]
    reps = {"te": 2, "tg": 2, "hi": 1, "hg": 1} if split.startswith("train") else {"te": 1, "tg": 1, "hi": 1, "hg": 1}
    t0, n = time.time(), 0
    with open(out, "w", encoding="utf-8") as f:
        for r in rows:
            lang = "te" if r["lang"] in ("te", "tg") else "hi"
            text = ct.to_script(r["query"], lang)
            for _ in range(reps[r["lang"]]):
                x, voice = speak(lang, text)
                if x is None: continue
                heard = hear(lang, x)
                f.write(json.dumps({**r, "kind": "asr", "spoken": text, "voice": voice, "heard": heard}, ensure_ascii=False) + "\n"); n += 1
            if n % 100 < reps[r["lang"]]: print(f"{n} clips, {time.time() - t0:.0f}s: {r['query']} → {heard}", flush=True)
    print(f"done: {n} clips in {time.time() - t0:.0f}s → {out}")
