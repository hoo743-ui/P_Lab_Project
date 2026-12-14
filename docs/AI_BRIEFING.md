# AI 설명(LLM 브리핑) 연동 안내

판정 결과 화면의 **AI 설명** 칸을 누가, 언제, 어떻게 채우는지 정리한 문서다. 코드와 검증 기록은 [ai/briefing/README.md](../ai/briefing/README.md)를 본다.

## 1. 한 줄 요약

**프론트·백엔드 코드는 바뀌지 않는다.** EC2의 `ai-worker`가 DB에서 설명이 비어 있는 결과를 찾아 학과 GPU 서버의 LLM으로 문장을 만들고, 검사를 통과한 문장만 원래 있던 칸에 써 넣는다.

```
브라우저 → nginx → backend → ai(LSTM-AE 판정) → RDS 저장 (설명 칸은 PENDING)
                                                     ↑
EC2 ai-worker ── 5초마다 PENDING 확인 ──────────────┘
      │ 입력 축약 → LLM 호출 → 검사 → SUCCESS/FAILED로 기록
      ▼
학과 GPU 서버 LLM (Qwen2.5-3B + LoRA, 토큰 인증)
```

## 2. 바뀐 결정

| 항목 | 이전 | 지금 |
|---|---|---|
| 학과 GPU 서버 역할 | 학습 전용, EC2는 접속하지 않음 | 학습 + LLM 설명 생성 (팀 포트, 토큰 인증) |
| LLM 사용 방식 | 외부 API 키 | 학과 서버에서 오픈 모델 직접 실행 (Qwen2.5-3B + LoRA) |
| 설명 생성 위치 | 미정 | EC2 `ai-worker` (백엔드와 별도 컨테이너) |

LSTM-AE 판정 기준(임계값, 등급 30분·3시간)은 그대로다. LLM은 판정을 바꾸지 않는다.

## 3. 채우는 칸 (기존 컬럼)

| 화면 | 테이블.컬럼 | 상태 컬럼 |
|---|---|---|
| 센서 판정 화면의 센서별 설명 | `sensor_results.ai_explanation` | `explanation_status` |
| 설비 결과의 AI 설명 | `analysis_results.ai_explanation` | `explanation_status` |
| 세션 전체 요약 (현재 화면 없음) | `analysis_sessions.ai_summary` | `summary_status` |

## 4. 백엔드·프론트가 알아둘 것

- 상태 값은 **`PENDING`, `SUCCESS`, `FAILED`만** 쓴다. 판정 코드가 `ExplanationStatus.valueOf`로 읽기 때문에 다른 값을 넣으면 안 된다.
- 분석 직후에는 `PENDING`이다. 워커가 몇 초~수십 초 뒤에 채우므로 **새로고침해야** 보인다.
- 정상 센서는 설명이 없으므로 `FAILED`("AI 설명이 없습니다")가 된다.
- 워커는 `explanation_status='PENDING'`인 행만 고친다. 백엔드가 쓴 값을 덮어쓰지 않는다.
- 워커가 꺼져 있거나 LLM 서버가 안 되면 `PENDING`으로 남는다 (3번 실패하면 `FAILED`).
- 워커는 `judgments`를 **읽기만** 한다. 같은 설비의 지난 분석에서 사람이 내린 판정을 과거 사례로 문장에 넣는다.

## 5. 운영

- 켜기: 서버의 `deploy/.env`에 `COMPOSE_PROFILES=briefing`, `LLM_URL`, `LLM_TOKEN`을 채우고 `./deploy.sh`
- 끄기: `COMPOSE_PROFILES=`로 비우고 `./deploy.sh` (워커만 내려간다)
- 로그: `docker compose -f docker-compose.prod.yml logs -f ai-worker`
- 주소·토큰 실제 값은 팀 노션에만 둔다. 저장소에는 적지 않는다.
