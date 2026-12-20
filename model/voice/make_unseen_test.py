"""Spoken test in a voice never used for training (AI4Bharat vits_rasa_13, Telugu female sid 19, conversational style)."""
import sys, os, json, random, numpy as np
sys.path.insert(0, os.path.dirname(__file__))
import sherpa_onnx as so, casual_translit as ct, make_asr_data as m
HERE = os.path.dirname(__file__); random.seed(11)
R13 = so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(vits=so.OfflineTtsVitsModelConfig(
    model=f"{HERE}/dl/rasa13/model.onnx", tokens=f"{HERE}/dl/rasa13/tokens.txt"), num_threads=4)))
rows = [json.loads(l) for l in open(f"{HERE}/../train/data/test.jsonl", encoding="utf-8")]
rows = [r for r in rows if r["lang"] in ("te", "tg")]
out = open(f"{HERE}/asr_data/test_unseen.asr.jsonl", "w", encoding="utf-8")
for r in rows:
    g = so.GenerationConfig(); g.sid = 19; g.speed = random.uniform(0.9, 1.1); g.extra = {"emotion_id": random.choice(["0", "4", "8"])}
    a = R13.generate(ct.to_script(r["query"], "te"), g)
    x = np.array(a.samples, dtype=np.float32)
    x = np.interp(np.linspace(0, len(x) - 1, int(len(x) * 16000 / a.sample_rate)), np.arange(len(x)), x).astype(np.float32)
    p = float(np.mean(x ** 2)) + 1e-9; noise = np.random.default_rng(len(out.name)).standard_normal(len(x)).astype(np.float32)
    x = x * random.uniform(0.3, 1.0); x = x + noise * np.sqrt(float(np.mean(x ** 2)) / (10 ** (random.uniform(15, 35) / 10)))
    out.write(json.dumps({**r, "kind": "asr", "voice": "rasa13-te-f", "heard": m.hear("te", x)}, ensure_ascii=False) + "\n")
print("done", len(rows))
