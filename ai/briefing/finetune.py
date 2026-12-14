"""검증 통과 문장으로 LoRA 파인튜닝 (자기 증류).
데이터: eval_report_random*.csv 중 검사를 통과한 (입력 → LLM 문장) 쌍. 사람이 쓴 문장이 아니라 7B+스킬이 쓰고 검사를 통과한 문장이다.
목표: 긴 스킬 없이 짧은 지시문만으로 같은 형식을 지키는 작은 모델(3B).
평가: 학습에 안 쓴 입력(eval.py --random 300 --seed 1, 고정 세트)으로 비교한다.

실행 (학과 GPU 서버, GPU 1번에 다른 작업이 없을 때):
  CUDA_VISIBLE_DEVICES=1 python finetune.py eval_report_random_v1.csv [eval_report_random.csv ...]
"""
import csv
import json
import os
import random
import sys
import time

import torch.utils._pytree as p
if not hasattr(p, "register_pytree_node"):              # torch 2.1 + transformers 4.57 우회
    def _compat(cls, flatten_fn, unflatten_fn, **kwargs):
        return p._register_pytree_node(cls, flatten_fn, unflatten_fn)
    p.register_pytree_node = _compat

import torch
from peft import LoraConfig, get_peft_model
from transformers import AutoModelForCausalLM, AutoTokenizer

import run

BASE = os.getenv("FT_BASE", "Qwen/Qwen2.5-3B-Instruct")
EPOCHS, LR, BATCH, ACCUM, MAXLEN, SEED = 2, 2e-4, 4, 4, 512, 0


def load_pairs(paths):
    seen, pairs = set(), []
    for path in paths:
        with open(path, encoding="utf-8-sig") as fp:
            for r in csv.DictReader(fp):
                if r["severity"] != "ok" or not r["llm"].strip():
                    continue
                key = (r["stage"], r["input"])
                if key in seen:
                    continue
                seen.add(key)
                pairs.append((r["stage"], json.loads(r["input"]), r["llm"].strip()))
    return pairs


def encode(tok, stage, facts, answer):
    msg = [{"role": "system", "content": run.SHORT[stage]},
           {"role": "user", "content": "입력:\n" + json.dumps(facts, ensure_ascii=False)}]
    prompt = tok.apply_chat_template(msg, add_generation_prompt=True, tokenize=False)
    p_ids = tok(prompt, add_special_tokens=False)["input_ids"]
    a_ids = tok(answer + tok.eos_token, add_special_tokens=False)["input_ids"]
    ids = (p_ids + a_ids)[:MAXLEN]
    labels = ([-100] * len(p_ids) + a_ids)[:MAXLEN]          # 지시문·입력은 학습하지 않고 답만 학습
    return ids, labels


def main(paths):
    random.seed(SEED); torch.manual_seed(SEED)
    pairs = load_pairs(paths)
    by_stage = {}
    for s, *_ in pairs:
        by_stage[s] = by_stage.get(s, 0) + 1
    print(f"학습 쌍 {len(pairs)}개 {by_stage}", flush=True)

    tok = AutoTokenizer.from_pretrained(BASE)
    model = AutoModelForCausalLM.from_pretrained(BASE, dtype=torch.bfloat16).cuda()
    model.gradient_checkpointing_enable()
    model.enable_input_require_grads()
    model = get_peft_model(model, LoraConfig(r=16, lora_alpha=32, lora_dropout=0.05, task_type="CAUSAL_LM",
                                              target_modules=["q_proj", "k_proj", "v_proj", "o_proj"]))
    model.print_trainable_parameters()
    data = [encode(tok, *x) for x in pairs]
    opt = torch.optim.AdamW([q for q in model.parameters() if q.requires_grad], lr=LR)
    steps = EPOCHS * (len(data) // (BATCH * ACCUM) + 1)
    sched = torch.optim.lr_scheduler.LambdaLR(opt, lambda i: max(0.0, 1 - i / steps))
    pad = tok.pad_token_id if tok.pad_token_id is not None else tok.eos_token_id

    model.train()
    t0, step = time.time(), 0
    for ep in range(EPOCHS):
        random.shuffle(data)
        total, n = 0.0, 0
        for i in range(0, len(data), BATCH):
            batch = data[i:i + BATCH]
            L = max(len(x) for x, _ in batch)
            ids = torch.tensor([x + [pad] * (L - len(x)) for x, _ in batch]).cuda()
            lab = torch.tensor([y + [-100] * (L - len(y)) for _, y in batch]).cuda()
            att = torch.tensor([[1] * len(x) + [0] * (L - len(x)) for x, _ in batch]).cuda()
            loss = model(input_ids=ids, attention_mask=att, labels=lab).loss / ACCUM
            loss.backward()
            total += loss.item() * ACCUM; n += 1
            if n % ACCUM == 0:
                torch.nn.utils.clip_grad_norm_([q for q in model.parameters() if q.requires_grad], 1.0)
                opt.step(); sched.step(); opt.zero_grad(); step += 1
                if step % 10 == 0:
                    print(f"  epoch {ep + 1} step {step}/{steps} loss {total / n:.4f} ({time.time() - t0:.0f}초)", flush=True)
        print(f"epoch {ep + 1} 평균 loss {total / max(n, 1):.4f}", flush=True)

    out = f"adapters/lora-{BASE.split('/')[-1]}-{time.strftime('%Y%m%d-%H%M')}"
    os.makedirs(out, exist_ok=True)
    model.save_pretrained(out)
    with open(f"{out}/train_info.json", "w", encoding="utf-8") as fp:
        json.dump({"base": BASE, "pairs": len(pairs), "by_stage": by_stage, "epochs": EPOCHS, "lr": LR,
                   "batch": BATCH * ACCUM, "lora": {"r": 16, "alpha": 32, "targets": "q,k,v,o"},
                   "data": paths, "seconds": round(time.time() - t0)}, fp, ensure_ascii=False, indent=2)
    print(f"저장: {out}", flush=True)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        sys.exit("사용법: python finetune.py eval_report_random_v1.csv [다른 csv ...]")
    main(sys.argv[1:])
