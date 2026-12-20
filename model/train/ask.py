import sys, os, torch
sys.path.insert(0, os.path.dirname(__file__))
from transformers import AutoTokenizer, AutoModelForCausalLM
from tools import compact_messages
M = sys.argv[1]
tok = AutoTokenizer.from_pretrained(M); model = AutoModelForCausalLM.from_pretrained(M, dtype=torch.bfloat16).to("mps").eval()
for q in sys.argv[2:]:
    p = tok.apply_chat_template(compact_messages(q), tokenize=False, add_generation_prompt=True)
    ids = tok(p, return_tensors="pt", add_special_tokens=False).to("mps")
    out = model.generate(**ids, max_new_tokens=60, do_sample=False)
    print(q, "->", tok.decode(out[0][ids["input_ids"].shape[1]:], skip_special_tokens=False).split("<end_function_call>")[0])
