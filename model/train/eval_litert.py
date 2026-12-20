"""
Scores the phone-format model (.litertlm, int8) with the same LiteRT-LM engine the app uses, on the Mac CPU.
Usage: .venv-convert/bin/python train/eval_litert.py <model.litertlm> <label> [bos|nobos] [limit]
"""
import json, os, sys, time
sys.path.insert(0, os.path.dirname(__file__))
import litert_lm as L
from evaluate import parse_call, same, args_match
HERE = os.path.dirname(__file__)
PROMPT = json.load(open(os.path.join(HERE, "..", "..", "android", "app", "src", "main", "assets", "brain", "prompt.json"), encoding="utf-8"))

def main():
    path, label = sys.argv[1], sys.argv[2]
    bos = (sys.argv[3] if len(sys.argv) > 3 else "nobos") == "bos"
    limit = int(sys.argv[4]) if len(sys.argv) > 4 else None
    # TEST=<file> scores another set (e.g. the spoken test set); default is the frozen 363-question test
    rows = [json.loads(l) for l in open(os.environ.get("TEST") or os.path.join(HERE, "data", "test.jsonl"), encoding="utf-8")][:limit]
    eng = L.Engine(path, backend=L.Backend.CPU, max_num_tokens=1024, cache_dir=os.path.join(HERE, "..", "out", "litert-cache"))
    preds, t0 = [], time.time()
    for r in rows:
        with eng.create_session(apply_prompt_template=False, max_output_tokens=64) as s:
            s.run_prefill([(("<bos>" if bos else "") if not PROMPT["prefix"].startswith("<bos>") else "") + PROMPT["prefix"] + r["query"] + PROMPT["suffix"]])
            text = s.run_decode().texts[0]
        preds.append({**r, "raw": text, "pred": parse_call(text)})
    def score(rs):
        n = len(rs); fn = sum(1 for r in rs if r["pred"] and r["pred"]["name"] == r["call"]["name"])
        wa = [r for r in rs if "amount" in r["call"]["arguments"]]
        amt = sum(1 for r in wa if r["pred"] and same(r["pred"]["arguments"].get("amount"), r["call"]["arguments"]["amount"]))
        ex = sum(1 for r in rs if r["pred"] and r["pred"]["name"] == r["call"]["name"] and args_match(r["call"]["arguments"], r["pred"]["arguments"]))
        return {"n": n, "function": round(100 * fn / n, 1), "amount": round(100 * amt / len(wa), 1) if wa else None, "exact": round(100 * ex / n, 1)}
    res = {"label": label, "bos": bos, "seconds": round(time.time() - t0, 1), "overall": score(preds),
           "by_lang": {l: score([p for p in preds if p["lang"] == l]) for l in sorted({p["lang"] for p in preds})}}
    json.dump({**res, "predictions": preds}, open(os.path.join(HERE, "results", f"{label}.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(json.dumps(res))

if __name__ == "__main__":
    main()
