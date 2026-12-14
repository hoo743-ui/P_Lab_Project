#!/bin/bash
# 학과 GPU 서버 cron(*/5 * * * *)용: LLM 서버가 꺼져 있으면 다시 켠다.
#   토큰은 ~/.llm_token(chmod 600), 모델·어댑터는 ~/.llm_env(LLM_MODEL, LLM_ADAPTER)에 둔다. 레포에는 적지 않는다.
cd "$(dirname "$0")/.." || exit 1
if curl -s -m 5 http://localhost:${LLM_PORT:-60020}/health | grep -q '"ok"'; then exit 0; fi
if pgrep -f "service/llm_server.py" > /dev/null; then exit 0; fi
if pgrep -f "eval.py|finetune.py" > /dev/null; then exit 0; fi     # GPU를 쓰는 평가·학습 중에는 켜지 않는다
[ -s ~/.llm_token ] || exit 1
export LLM_TOKEN="$(cat ~/.llm_token)" CUDA_VISIBLE_DEVICES=${CUDA_VISIBLE_DEVICES:-1}
[ -f ~/.llm_env ] && set -a && . ~/.llm_env && set +a
nohup python service/llm_server.py >> llm_server.log 2>&1 &
echo "$(date '+%F %T') 재시작" >> keep_llm.log
