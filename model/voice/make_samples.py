"""Prepare the downloaded voices for sherpa-onnx and make listening samples + timings (Mac).
Usage: .venv-voice/bin/python -I voice/make_samples.py   (from model/)"""
import json, os, shutil, time, sys
import numpy as np, onnx, soundfile as sf, sherpa_onnx as so

D = "voice/dl"; OUT = "voice/samples"; P = "voice/ready"
ESPEAK = f"{D}/vits-piper-hi_IN-rohan-medium-int8/espeak-ng-data"
os.makedirs(P, exist_ok=True)

def prep_piper(name, src_dir, onnx_name):
    """sherpa-onnx needs Piper's config as ONNX metadata plus a tokens.txt (its add-meta-data step)."""
    dst = f"{P}/{name}"; os.makedirs(dst, exist_ok=True)
    cfg = json.load(open(f"{src_dir}/{onnx_name}.json"))
    if not os.path.exists(f"{dst}/model.onnx"):
        m = onnx.load(f"{src_dir}/{onnx_name}")
        meta = {"model_type": "vits", "comment": "piper", "language": cfg["language"]["name_english"], "voice": cfg["espeak"]["voice"],
                "has_espeak": 1, "n_speakers": cfg["num_speakers"], "sample_rate": cfg["audio"]["sample_rate"]}
        for k, v in meta.items():
            e = m.metadata_props.add(); e.key = k; e.value = str(v)
        onnx.save(m, f"{dst}/model.onnx")
    with open(f"{dst}/tokens.txt", "w", encoding="utf-8") as f:
        for s, ids in cfg["phoneme_id_map"].items(): f.write(f"{s} {ids[0]}\n")
    return dst

def piper(path, threads):
    return so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(
        vits=so.OfflineTtsVitsModelConfig(model=f"{path}/model.onnx" if os.path.exists(f"{path}/model.onnx") else path + "/hi_IN-rohan-medium.onnx",
                                         tokens=f"{path}/tokens.txt", data_dir=ESPEAK), num_threads=threads)))

ST = f"{D}/sherpa-onnx-supertonic-3-tts-int8-2026-05-11"
def supertonic(threads):
    return so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(supertonic=so.OfflineTtsSupertonicModelConfig(
        duration_predictor=f"{ST}/duration_predictor.int8.onnx", text_encoder=f"{ST}/text_encoder.int8.onnx", vector_estimator=f"{ST}/vector_estimator.int8.onnx",
        vocoder=f"{ST}/vocoder.int8.onnx", tts_json=f"{ST}/tts.json", unicode_indexer=f"{ST}/unicode_indexer.bin", voice_style=f"{ST}/voice.bin"), num_threads=threads)))

LINES = {
    "te": "రవి, మీ బైక్ ఈఎంఐ శుక్రవారం ఉంది. ఐసిఐసిఐ లో రెండు వేల మూడు వందల యాభై రూపాయలు తక్కువ ఉన్నాయి. గురువారం సాయంత్రం ఆరు లోపు ఎస్బిఐ నుంచి మార్చండి.",
    "te_mixed": "Ravi, మీ bike EMI శుక్రవారం ఉంది. ICICI లో ₹2,350 తక్కువ ఉన్నాయి.",
    "hi": "रवि, आपकी बाइक ईएमआई शुक्रवार को है। आईसीआईसीआई में दो हज़ार तीन सौ पचास रुपये कम हैं। गुरुवार शाम छह बजे तक एसबीआई से पैसे डाल दीजिए।",
    "en": "Ravi, your bike EMI is due on Friday. ICICI is short by two thousand three hundred and fifty rupees. Move it from SBI by Thursday, 6 pm.",
}

def say(tts, text, out, **gen):
    t = time.time()
    if gen:
        g = so.GenerationConfig(); g.sid = gen.get("sid", 0); g.speed = 1.0
        if "lang" in gen: g.extra = {"lang": gen["lang"]}
        a = tts.generate(text, g)
    else:
        a = tts.generate(text, sid=0, speed=1.0)
    secs = time.time() - t; dur = len(a.samples) / a.sample_rate
    sf.write(out, np.array(a.samples), a.sample_rate)
    print(f"{os.path.basename(out):34s} audio {dur:5.1f}s  made in {secs:4.2f}s  RTF {secs/dur:.3f}", flush=True)
    return out

if __name__ == "__main__":
    th = 4
    for v in ("venkatesh", "padmavathi"):
        p = prep_piper(f"piper-te-{v}", f"{D}/piper-te-{v}", f"te_IN-{v}-medium.onnx")
        t = piper(p, th)
        say(t, LINES["te"], f"{OUT}/te_{v}.wav"); say(t, LINES["te_mixed"], f"{OUT}/te_mixed_{v}.wav")
    rohan = f"{D}/vits-piper-hi_IN-rohan-medium-int8"
    say(piper(rohan, th), LINES["hi"], f"{OUT}/hi_rohan.wav")
    st = supertonic(th)
    for sid in (0, 5):
        say(st, LINES["hi"], f"{OUT}/hi_supertonic_v{sid}.wav", sid=sid, lang="hi")
        say(st, LINES["en"], f"{OUT}/en_supertonic_v{sid}.wav", sid=sid, lang="en")
