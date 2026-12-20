#!/bin/zsh
# Round 7 checkpoint choice on VALIDATION only (val3 clean + val3 spoken). Usage: train/ckpt_sweep.sh [round]
R=${1:-7}; cd "$(dirname $0)/.."
for ck in out/ckpt$R/checkpoint-*(n); do
  step=${ck##*-}; m=out/r$R-step$step
  [ -f train/results/r$R-s$step-val.json ] && continue
  .venv/bin/python train/merge_ckpt.py out/bounceguard-brain-r3 $ck $m > /dev/null 2>&1 || { echo "merge failed $ck"; continue; }
  .venv-convert/bin/python train/convert.py $m $m.litertlm > /dev/null 2>&1 || { echo "convert failed $ck"; continue; }
  TEST=train/data/val3.jsonl .venv-convert/bin/python train/eval_litert.py ${m}_q8_ekv1024.litertlm r$R-s$step-val bos > /dev/null 2>&1
  TEST=train/data/design_val3_spoken.jsonl .venv-convert/bin/python train/eval_litert.py ${m}_q8_ekv1024.litertlm r$R-s$step-vsp bos > /dev/null 2>&1
  python3 -c "
import json
a=json.load(open('train/results/r$R-s$step-val.json'))['overall']; b=json.load(open('train/results/r$R-s$step-vsp.json'))['overall']
print('step $step  val clean', a['function'], a['amount'], ' | val spoken', b['function'], b['amount'])"
  rm -rf $m
done
