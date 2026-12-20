#!/bin/zsh
# waits for the charger, then trains round 7 (from r3, LR 5e-5, 1 epoch, checkpoint every 100 steps, all kept)
cd "$(dirname $0)/.."
until pmset -g batt | grep -q "AC Power"; do sleep 15; done
echo "on AC at $(date +%H:%M), starting round 7"
ROUND=7 EPOCHS=1 LR=5e-5 SAVE_STEPS=100 KEEP=all START_FROM=out/bounceguard-brain-r3 PYTORCH_ENABLE_MPS_FALLBACK=1 .venv/bin/python train/finetune.py > out/finetune-r7.log 2>&1
echo "exit $?" >> out/finetune-r7.log
