"""
LoRA fine-tune of FunctionGemma 270M on our dataset (build spec 7.5 step 3), on the Mac's GPU (MPS).
Loss is only on the function call the model must write, not on the prompt.
Usage: .venv/bin/python train/finetune.py   -> out/bounceguard-brain (merged full model)
"""
import json, os, sys, time
import torch
from datasets import Dataset
from peft import LoraConfig
from transformers import AutoTokenizer, AutoModelForCausalLM
from trl import SFTConfig, SFTTrainer
sys.path.insert(0, os.path.dirname(__file__))
from tools import compact_messages

HERE = os.path.dirname(__file__)
BASE = os.path.join(HERE, "..", "functiongemma-270m-it")
OUT = os.path.join(HERE, "..", "out")

tok = AutoTokenizer.from_pretrained(BASE)

def to_pc(row):
    msgs = compact_messages(row["query"])
    prompt = tok.apply_chat_template(msgs, tokenize=False, add_generation_prompt=True)
    full = tok.apply_chat_template(msgs + [{"role": "assistant", "tool_calls": [{"type": "function", "function": row["call"]}]}],
                                   tokenize=False)
    assert full.startswith(prompt)
    return {"prompt": prompt, "completion": full[len(prompt):]}

def load(split):
    rows = [json.loads(l) for l in open(os.path.join(HERE, "data", f"{split}.jsonl"), encoding="utf-8")]
    return Dataset.from_list([to_pc(r) for r in rows])

def main():
    R = os.environ.get("ROUND", "")
    train, val = load("train" + R), load("val" + R)
    print("example completion:", train[0]["completion"])
    start = os.environ.get("START_FROM", BASE)   # round 3 continues from round 2
    print("starting from", start)
    model = AutoModelForCausalLM.from_pretrained(start, dtype=torch.bfloat16, attn_implementation="eager")
    cfg = SFTConfig(
        output_dir=os.path.join(OUT, "ckpt" + R), num_train_epochs=float(os.environ.get("EPOCHS", "3")), per_device_train_batch_size=4, gradient_accumulation_steps=2,
        per_device_eval_batch_size=4, learning_rate=float(os.environ.get("LR", "2e-4")), lr_scheduler_type="cosine", warmup_steps=20, logging_steps=20,
        eval_strategy="epoch", save_strategy="steps", save_steps=int(os.environ.get("SAVE_STEPS", "200")), save_total_limit=None if os.environ.get("KEEP") == "all" else 1, bf16=True, max_length=2048, completion_only_loss=True,
        report_to=[], dataset_kwargs={"add_special_tokens": False}, seed=7,
    )
    lora = LoraConfig(r=16, lora_alpha=32, lora_dropout=0.05, target_modules="all-linear", task_type="CAUSAL_LM")
    trainer = SFTTrainer(model=model, args=cfg, train_dataset=train, eval_dataset=val, processing_class=tok, peft_config=lora)
    t = time.time(); trainer.train(resume_from_checkpoint=bool(os.environ.get("RESUME")));   # RESUME=1 continues after a power cut
    print(f"train time {time.time() - t:.0f}s")
    merged = trainer.model.merge_and_unload()
    dst = os.path.join(OUT, "bounceguard-brain" + ("-r" + R if R else ""))
    merged.save_pretrained(dst, safe_serialization=True); tok.save_pretrained(dst)
    print("saved", dst)

if __name__ == "__main__":
    main()
