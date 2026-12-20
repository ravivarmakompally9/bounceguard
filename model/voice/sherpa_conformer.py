import sys, time, sherpa_onnx as so
sys.path.insert(0, "voice"); import compare_stt as c
r = so.OfflineRecognizer.from_nemo_ctc(model="voice/ready/conformer-te/model.int8.onnx", tokens="voice/ready/conformer-te/tokens.txt", num_threads=4)
for p in sys.argv[1:]:
    a = c.load16(p); st = r.create_stream(); st.accept_waveform(16000, a); t = time.time(); r.decode_stream(st)
    print(f"sherpa-conformer {time.time()-t:.2f}s {st.result.text}")
