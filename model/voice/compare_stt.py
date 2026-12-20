"""Run every Telugu listener on the same recordings: Shruti (sherpa), IndicConformer (onnx-asr), Whisper-tiny-te (sherpa).
Usage: .venv-voice/bin/python -I voice/compare_stt.py <wav files...>"""
import sys, time, numpy as np, soundfile as sf, sherpa_onnx as so, onnx_asr
sys.path.insert(0, "voice"); import stt_check as s
def load16(p):
    a, sr = sf.read(p, dtype="float32")
    if a.ndim > 1: a = a.mean(1)
    if sr != 16000:
        n = int(len(a) * 16000 / sr); a = np.interp(np.linspace(0, len(a) - 1, n), np.arange(len(a)), a).astype(np.float32)
    return a
shruti = s.rec("te")
W = "voice/dl/whisper-tiny-te"
whisper = so.OfflineRecognizer.from_whisper(encoder=f"{W}/encoder.int8.onnx", decoder=f"{W}/decoder.int8.onnx", tokens=f"{W}/tokens.txt", language="te", task="transcribe", num_threads=4)
conf = onnx_asr.load_model("nemo-conformer-ctc", "voice/dl/conformer-te", quantization="int8")
def sherpa(r, a):
    st = r.create_stream(); st.accept_waveform(16000, a); t = time.time(); r.decode_stream(st); return st.result.text, time.time() - t
def main():
    for p in sys.argv[1:]:
      a = load16(p); print(f"\n{p.split('/')[-1]}  ({len(a)/16000:.1f}s)")
      for name, f in [("Shruti", lambda: sherpa(shruti, a)), ("Whisper-te", lambda: sherpa(whisper, a)),
                      ("Conformer", lambda: (lambda t0: (conf.recognize(a, sample_rate=16000), time.time() - t0))(time.time()))]:
          try: txt, dt = f(); print(f"  {name:11s} {dt:4.2f}s  {txt}")
          except Exception as e: print(f"  {name:11s} error {str(e)[:150]}")

if __name__ == "__main__": main()
