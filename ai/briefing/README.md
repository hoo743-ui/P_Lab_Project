# AI 설명 (LLM 브리핑)

LSTM-AE 판정 결과(등급·경보 시간·이상 센서)를 사람이 읽는 문장으로 바꾼다. **판정은 바꾸지 않는다.** 숫자·등급·센서는 모두 판정 결과에서 가져오고, LLM은 문장만 만든다.

## 구조

```
EC2 ai-worker (service/worker.py)
  │ 5초마다 RDS에서 설명이 PENDING인 결과를 찾음
  │ 입력 축약 → 학과 서버 LLM 호출 → 검사(run.py) → 통과한 문장만 DB에 씀
  ▼
학과 GPU 서버 llm_server.py (팀 포트, X-Internal-Token 인증)
  Qwen2.5-3B-Instruct + LoRA 어댑터 (또는 7B + 스킬 전문)
```

프론트·백엔드 코드는 바꾸지 않는다. 원래 설계된 칸만 채운다.

| 단계 | 스킬 | 채우는 칸 |
|---|---|---|
| 이상 센서 설명 | `skills/02_sensor_explain.md` | `sensor_results.ai_explanation / explanation_status` |
| 설비 브리핑 | `skills/03_equipment_brief.md` | `analysis_results.ai_explanation / explanation_status` |
| 전체 요약 | `skills/04_session_summary.md` | `analysis_sessions.ai_summary / summary_status` |

- 상태 값은 `PENDING`, `SUCCESS`, `FAILED`만 쓴다. 정상 센서는 설명이 없으므로 `FAILED`가 된다.
- 워커는 `explanation_status='PENDING'`인 행만 고친다. 워커가 꺼져 있으면 `PENDING`으로 남는다.
- **사람 판정 → 과거 사례:** 같은 설비의 가장 최근 과거 분석에서 사람이 내린 판정(`judgments`)을 읽는다. 하나라도 `ACTUAL_ANOMALY`면 "실제 이상", 전부 `NORMAL`이면 "오경보", 판정이 없으면 사례를 언급하지 않는다.

## 하네스 (run.py)

입력 축약 → 스킬 → 생성 → 단계별 검사 → 실패하면 쓰지 않음(FAILED).

검사 항목:
- 숫자·센서가 입력에 있는 것인지, 등급 단어가 맞는지
- 금지 표현(원인 단정 등), 한자·일본어 섞임
- 문장 수, 요약의 설비 순서·개수·누락
- 과거 사례 인용: 실제 이상에는 "정비 이력", 오경보에는 "가동 기록". 사례가 없으면 "사례"를 언급하지 않음

실패 시 쓰는 템플릿도 같은 검사를 통과해야 한다 (`ai/tests/test_briefing.py`).

## 검증 기록

| 단계 | 모델 | 결과 |
|---|---|---|
| 고정 세트(경계값 포함) + 실제 3대 | 7B + 스킬 | 50/50 |
| 무작위 1,006문장 (seed 0) | 7B + 스킬 | 998/1,006 (실패 8건은 모두 검사가 막음) |
| 학습에 안 쓴 입력 304문장 (seed 1) | 3B 기본 + 짧은 지시문 | 37/304 (12%) |
| 〃 | 3B 기본 + 스킬 전문 | 237/304 (78%) |
| 〃 | **3B + LoRA + 짧은 지시문** | **304/304 (100%)** |
| 과거 사례를 무작위로 섞은 300문장 (seed 2) | 3B + LoRA | 298/300 |

LoRA 학습: 7B 출력 중 검사를 통과한 (입력 → 문장) 쌍으로 3B를 학습 (r16, alpha32, q/k/v/o, 2 epoch, 학습 파라미터 0.24%).

한계:
- 같은 검사로 걸러낸 데이터로 학습했다 (자기 증류). 새 지식을 배운 것이 아니라 형식을 맞추는 법을 배운 것이다.
- 평가 입력이 학습 입력과 같은 분포다.
- 아직 사람 피드백으로 학습하지 않았다. 워커가 남기는 기록(`BRIEF_LOG`)이 다음 학습 데이터다.
- 같은 등급 설비가 여럿일 때 요약 순서를 바꾸는 실수가 남아 있다 (검사가 막음).

## 실행

### 학과 GPU 서버

공용 Python 환경을 그대로 쓴다. 가상환경을 만들지 않고 패키지를 임의로 설치·업그레이드하지 않는다.
확인한 환경: torch 2.1.2, transformers 4.57.2, peft 0.10.0, accelerate 1.6.0.

```bash
cd ai/briefing
python test_checks.py                                  # 검사기 테스트 (GPU 불필요)
python eval.py --dry                                   # 흐름만 확인
CUDA_VISIBLE_DEVICES=1 python eval.py --model Qwen/Qwen2.5-7B-Instruct --random 1000
CUDA_VISIBLE_DEVICES=1 python finetune.py eval_report_random.csv      # → adapters/lora-...
```

LLM 서버는 cron으로 유지한다. 토큰과 모델 설정은 홈 폴더 파일에 두고 레포에는 적지 않는다.

```bash
# ~/.llm_token : EC2 deploy/.env 의 LLM_TOKEN과 같은 값 (chmod 600)
# ~/.llm_env   : LLM_MODEL=..., LLM_ADAPTER=<어댑터 폴더 절대경로>
crontab -e     # */5 * * * * <레포 경로>/ai/briefing/service/keep_llm.sh
curl -s localhost:60020/health
```

### EC2

`deploy/.env`에 `LLM_URL`, `LLM_TOKEN`을 채우고 `COMPOSE_PROFILES=briefing`을 넣으면 `./deploy.sh`가 `ai-worker`도 띄운다.

| 환경변수 | 설명 |
|---|---|
| `LLM_URL` | 학과 서버 LLM 주소 (레포에 적지 않음) |
| `LLM_TOKEN` | 학과 서버 `~/.llm_token`과 같은 값 |
| `WORKER_INTERVAL` | 확인 주기(초), 기본 5 |
| `BRIEF_LOG` | 생성 기록 파일 (다음 학습 데이터) |

### 레포에 올리지 않는 것

어댑터·모델, 평가 결과 CSV, `pred_*.json`, 생성 기록(`*.jsonl`), 토큰, 서버 주소.
