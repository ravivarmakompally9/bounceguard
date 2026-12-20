import torch, time
from transformers import AutoTokenizer, AutoModelForCausalLM
M = "functiongemma-270m-it"
tok = AutoTokenizer.from_pretrained(M)
tools = [{"type":"function","function":{"name":"check_spend","description":"Can the user afford a purchase","parameters":{"type":"object","properties":{
  "amount":{"type":"number","description":"Rupees"},"when":{"type":"string","description":"today, after_salary or a date"}},"required":["amount"]}}}]
msgs = [{"role":"developer","content":"You are a model that can do function calling with the following functions"},
        {"role":"user","content":"Can I buy a 15k phone after salary?"},
        {"role":"assistant","tool_calls":[{"type":"function","function":{"name":"check_spend","arguments":{"amount":15000,"when":"after_salary"}}}]}]
full = tok.apply_chat_template(msgs, tools=tools, tokenize=False)
prompt = tok.apply_chat_template(msgs[:2], tools=tools, tokenize=False, add_generation_prompt=True)
print("PROMPT>>>", prompt); print("TARGET>>>", full[len(prompt):])
dev = "mps"
model = AutoModelForCausalLM.from_pretrained(M, dtype=torch.bfloat16).to(dev)
ids = tok(prompt, return_tensors="pt", add_special_tokens=False).to(dev)
t=time.time(); out = model.generate(**ids, max_new_tokens=48, do_sample=False)
print("BASE OUT>>>", tok.decode(out[0][ids["input_ids"].shape[1]:], skip_special_tokens=False), f"({time.time()-t:.1f}s)")
