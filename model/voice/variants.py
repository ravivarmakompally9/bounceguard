"""Which spellings make padmavathi/rohan say bank names and amounts clearly? Speak each, listen back with Shruti."""
import sys; sys.path.insert(0, "voice")
import make_samples as m, stt_check as s, sherpa_onnx as so
def tts(path, model):
    return so.OfflineTts(so.OfflineTtsConfig(model=so.OfflineTtsModelConfig(vits=so.OfflineTtsVitsModelConfig(model=model, tokens=path + "/tokens.txt", data_dir=m.ESPEAK), num_threads=4)))
te = tts("voice/ready/piper-te-padmavathi", "voice/ready/piper-te-padmavathi/model.int8.onnx")
hi = tts("voice/dl/vits-piper-hi_IN-rohan-medium-int8", "voice/dl/vits-piper-hi_IN-rohan-medium-int8/hi_IN-rohan-medium.onnx")
rte, rhi = s.rec("te"), s.rec("hi")
import soundfile as sf, numpy as np, time
def check(t, r, text, tag):
    a = t.generate(text, sid=0, speed=float(sys.argv[1]) if len(sys.argv) > 1 else 1.0)
    p = f"voice/samples/v_{tag}.wav"; sf.write(p, np.array(a.samples), a.sample_rate)
    a2, sr = sf.read(p, dtype="float32"); n = int(len(a2) * 16000 / sr)
    a2 = np.interp(np.linspace(0, len(a2) - 1, n), np.arange(len(a2)), a2).astype(np.float32)
    st = r.create_stream(); st.accept_waveform(16000, a2); r.decode_stream(st)
    print(f"{tag:8s} {text}\n         → {st.result.text}")
TE = [
 "ఎస్‌బిఐ లో", "ఎస్ బి ఐ లో", "ఎస్ బీ ఐ లో", "ఎస్.బీ.ఐ. లో",
 "ఐ సి ఐ సి ఐ లో", "ఐ సీ ఐ సీ ఐ లో", "ఐసీఐసీఐ లో",
 "హెచ్ డి ఎఫ్ సి", "హెచ్ డీ ఎఫ్ సీ",
 "బైక్ ఈ ఎం ఐ", "బైక్ ఈ ఎమ్ ఐ", "బైక్ ఈఎమ్ఐ",
 "6522 రూపాయలు", "ఆరు వేల ఐదు వందల ఇరవై రెండు రూపాయలు", "ఆరువేల ఐదువందల ఇరవైరెండు రూపాయలు",
 "రెండు వేల మూడు వందల యాభై రూపాయలు", "పదిహేను వేల రూపాయలు", "నూట తొంభై తొమ్మిది రూపాయలు",
 "క్రెడిట్ కార్డ్ కి", "క్రెడిట్ కార్డుకి",
]
HI = ["एसबीआई में", "एस बी आई में", "एस. बी. आई. में", "आई सी आई सी आई", "आईसीआईसीआई", "एचडीएफसी", "एच डी एफ सी",
      "बाइक ई एम आई", "बाइक ईएमआई", "6522 रुपये", "छह हज़ार पाँच सौ बाईस रुपये", "दो हज़ार तीन सौ पचास रुपये", "पंद्रह हज़ार रुपये"]
for i, t in enumerate(TE): check(te, rte, t, f"te{i}")
for i, t in enumerate(HI): check(hi, rhi, t, f"hi{i}")
