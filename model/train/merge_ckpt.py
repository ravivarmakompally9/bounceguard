"""Merge one LoRA checkpoint onto its starting model and save a plain model folder (for convert.py).
Usage: .venv/bin/python train/merge_ckpt.py <base_model_dir> <checkpoint_dir> <out_dir>"""
import sys, torch
from transformers import AutoModelForCausalLM, AutoTokenizer
from peft import PeftModel
base, ck, out = sys.argv[1:4]
m = AutoModelForCausalLM.from_pretrained(base, dtype=torch.bfloat16, attn_implementation="eager")
m = PeftModel.from_pretrained(m, ck).merge_and_unload()
m.save_pretrained(out, safe_serialization=True); AutoTokenizer.from_pretrained(base).save_pretrained(out); print("merged", out)
