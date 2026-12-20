"""
Scores a model on the test set (build spec 7.5 targets: right function >= 90%, right amount >= 95%).
Usage: .venv/bin/python train/evaluate.py <model_dir> <label> [limit]
Writes train/results/<label>.json with metrics and every prediction.
"""
import json, os, re, sys, time, collections
import torch
from transformers import AutoTokenizer, AutoModelForCausalLM
sys.path.insert(0, os.path.dirname(__file__))
from tools import TOOLS, SYSTEM, compact_messages
COMPACT = os.environ.get('PROMPT') == 'compact'

HERE = os.path.dirname(__file__)
BASE = os.path.join(HERE, "..", "functiongemma-270m-it")

def prompt_for(tok, query):
    if COMPACT: return tok.apply_chat_template(compact_messages(query), tokenize=False, add_generation_prompt=True)
    msgs = [{"role": "developer", "content": SYSTEM}, {"role": "user", "content": query}]
    return tok.apply_chat_template(msgs, tools=TOOLS, tokenize=False, add_generation_prompt=True)

def parse_value(s, i):
    if s.startswith("<escape>", i):
        j = s.index("<escape>", i + 8); return s[i + 8:j], j + 8
    if s[i] == "[":
        out, i = [], i + 1
        while i < len(s) and s[i] != "]":
            v, i = parse_value(s, i); out.append(v)
            if i < len(s) and s[i] == ",": i += 1
        return out, i + 1
    m = re.match(r"[^,}\]]+", s[i:]); raw = m.group(0).strip(); i += m.end()
    if raw in ("true", "false"): return raw == "true", i
    try: return (int(raw) if re.fullmatch(r"-?\d+", raw) else float(raw)), i
    except ValueError: return raw, i

def parse_call(text):
    m = re.search(r"call:(\w+)\{", text)
    if not m: return None
    name, s, i, args = m.group(1), text, m.end(), {}
    try:
        while i < len(s) and s[i] != "}":
            k = re.match(r"(\w+):", s[i:]); key = k.group(1); i += k.end()
            v, i = parse_value(s, i); args[key] = v
            if i < len(s) and s[i] == ",": i += 1
    except Exception:
        pass
    return {"name": name, "arguments": args}

def same(a, b):
    if isinstance(a, (int, float)) and isinstance(b, (int, float)) and not isinstance(a, bool) and not isinstance(b, bool):
        return abs(a - b) < 0.011
    if isinstance(a, str) and isinstance(b, str): return a.strip().lower() == b.strip().lower()
    return a == b

def args_match(gold, pred):
    g = {k: v for k, v in gold.items() if k != "text"}       # reminder text is free wording, not scored
    p = {k: v for k, v in pred.items() if k != "text"}
    return g.keys() == p.keys() and all(same(g[k], p[k]) for k in g)

def main():
    model_dir, label = sys.argv[1], sys.argv[2]
    limit = int(sys.argv[3]) if len(sys.argv) > 3 else None
    rows = [json.loads(l) for l in open(os.path.join(HERE, "data", "test.jsonl"), encoding="utf-8")][:limit]
    tok = AutoTokenizer.from_pretrained(BASE); tok.padding_side = "left"
    model = AutoModelForCausalLM.from_pretrained(model_dir, dtype=torch.bfloat16).to("mps").eval()
    preds, t0 = [], time.time()
    B = 16
    for s in range(0, len(rows), B):
        batch = rows[s:s + B]
        enc = tok([prompt_for(tok, r["query"]) for r in batch], return_tensors="pt", padding=True, add_special_tokens=False).to("mps")
        with torch.no_grad():
            out = model.generate(**enc, max_new_tokens=96, do_sample=False, pad_token_id=tok.pad_token_id)
        for r, o in zip(batch, out):
            text = tok.decode(o[enc["input_ids"].shape[1]:], skip_special_tokens=False)
            preds.append({**r, "raw": text.split("<start_function_response>")[0].replace("<pad>", ""), "pred": parse_call(text)})
    dt = time.time() - t0
    def score(rs):
        n = len(rs)
        fn = sum(1 for r in rs if r["pred"] and r["pred"]["name"] == r["call"]["name"])
        withamt = [r for r in rs if "amount" in r["call"]["arguments"]]
        amt = sum(1 for r in withamt if r["pred"] and same(r["pred"]["arguments"].get("amount"), r["call"]["arguments"]["amount"]))
        full = sum(1 for r in rs if r["pred"] and r["pred"]["name"] == r["call"]["name"] and args_match(r["call"]["arguments"], r["pred"]["arguments"]))
        return {"n": n, "function": round(100 * fn / n, 1), "amount": round(100 * amt / len(withamt), 1) if withamt else None,
                "exact": round(100 * full / n, 1)}
    res = {"label": label, "model": model_dir, "seconds": round(dt, 1), "overall": score(preds),
           "by_lang": {l: score([p for p in preds if p["lang"] == l]) for l in sorted({p["lang"] for p in preds})},
           "by_func": {f: score([p for p in preds if p["func"] == f]) for f in sorted({p["func"] for p in preds})}}
    os.makedirs(os.path.join(HERE, "results"), exist_ok=True)
    json.dump({**res, "predictions": preds}, open(os.path.join(HERE, "results", f"{label}.json"), "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print(json.dumps(res, indent=1))

if __name__ == "__main__":
    main()
