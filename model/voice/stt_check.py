"""Listen back to the spoken samples with Shruti (Moonshine-style) speech-to-text: a quick intelligibility and speed check."""
import sys, time, numpy as np, soundfile as sf, sherpa_onnx as so
def rec(lang, threads=4):
    d = f"voice/dl/shruti-{lang}"
    return so.OfflineRecognizer.from_moonshine(preprocessor=f"{d}/preprocess.onnx", encoder=f"{d}/encode.onnx",
        uncached_decoder=f"{d}/uncached_decode.onnx", cached_decoder=f"{d}/cached_decode.onnx", tokens=f"{d}/tokens.txt", num_threads=threads)
def hear(r, path):
    a, sr = sf.read(path, dtype="float32")
    if sr != 16000:
        n = int(len(a) * 16000 / sr); a = np.interp(np.linspace(0, len(a) - 1, n), np.arange(len(a)), a).astype(np.float32); sr = 16000
    s = r.create_stream(); s.accept_waveform(sr, a); t = time.time(); r.decode_stream(s)
    print(f"{path.split('/')[-1]:28s} {len(a)/sr:4.1f}s audio, {time.time()-t:4.2f}s → {s.result.text}", flush=True)
if __name__ == "__main__":
    te, hi = rec("te"), rec("hi")
    for f in ["te_venkatesh", "te_padmavathi", "te_mixed_venkatesh"]: hear(te, f"voice/samples/{f}.wav")
    for f in ["hi_rohan", "hi_supertonic_v5"]: hear(hi, f"voice/samples/{f}.wav")
    hear(te, "voice/samples/en_supertonic_v5.wav")
