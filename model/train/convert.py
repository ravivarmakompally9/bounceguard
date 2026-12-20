"""
Converts the fine-tuned model to the phone format: LiteRT-LM (.litertlm), int8 (build spec 7.5 step 3).
Run with the converter environment:
  .venv-convert/bin/python train/convert.py out/bounceguard-brain out/bounceguard-brain.litertlm
"""
import os, sys
from litert_torch.generative.examples.gemma3 import gemma3
from litert_torch.generative.utilities import converter
from litert_torch.generative.utilities.export_config import ExportConfig
from litert_torch.generative.layers import kv_cache

src, dst = sys.argv[1], sys.argv[2]
KV = 1024          # context the phone keeps: our prompt is about 420 tokens + the answer
PREFILL = [128, 512]   # read the question in small blocks (Google measured with 512)

model = gemma3.build_model_270m(src, mask_cache_size=KV)
export = ExportConfig()
export.kvcache_layout = kv_cache.KV_LAYOUT_TRANSPOSED
export.mask_as_input = True
os.makedirs(os.path.dirname(os.path.abspath(dst)), exist_ok=True)
converter.convert_to_litert(
    model, output_path=os.path.dirname(os.path.abspath(dst)), output_name_prefix=os.path.splitext(os.path.basename(dst))[0],
    prefill_seq_len=PREFILL, kv_cache_max_len=KV, quantize="dynamic_int8", export_config=export, output_format="litertlm",
    hf_tokenizer_model_path=os.path.join(src, "tokenizer.json"),
    start_token="<bos>", stop_tokens=["<end_of_turn>", "<start_function_response>"], llm_model_type="gemma3",
    jinja_prompt_template=open(os.path.join(src, "chat_template.jinja"), encoding="utf-8").read(),
)
print("done", dst)
