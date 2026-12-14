# ai

설비 센서 CSV를 받아 이상 여부, 이상 구간, 원인 센서를 돌려주는 FastAPI 서버와, 그 모델을 만드는 학습 코드.

## 폴더

| 폴더 | 내용 | 실행 위치 |
|---|---|---|
| `app/` | FastAPI 서빙. Docker 이미지에 들어가는 건 이 폴더뿐 | EC2, 로컬 |
| `training/` | 전처리 → 학습 → 임계값 → 번들 생성 | 학과 GPU 서버, 로컬 PC |
| `notebooks/` | 탐색·실험 기록. 실행 대상이 아니라 근거 자료 | 로컬 PC |
| `tests/` | CI가 도는 테스트 | CI, 로컬 |

### `app/` 안의 역할

| 파일 | 층 | 하는 일 |
|---|---|---|
| `main.py` | API | URL, 상태 코드, 토큰 검사. FastAPI 코드는 여기에만 |
| `csv_check.py` | 입력 | 필수 열, 시간 간격, 인코딩 검사 |
| `mock.py` | 개발용 | `AI_MOCK=1`일 때 고정 형식의 가짜 결과 |
| `model.py` | 계산 | `LSTMAE` 클래스. 학습 코드도 이걸 import (정의는 한 곳에만) |
| `bundle.py` | 계산 | 번들 적재 |
| `pipeline.py` | 계산 | 윈도우 → 점수 → 1시간 중앙값 → 경보 → 이벤트 |
| `levels.py` | 계산 | 등급(NORMAL/WARNING/DANGER), 건강 지수 |

## 내부 API

Spring Boot만 호출한다. 헤더 `X-Internal-Token` 필요.

| Method | URL | 설명 |
|---|---|---|
| GET | `/internal/health` | 동작 확인 |
| POST | `/internal/predict` | `text/csv` 하루치(20MB 이하) → 분석 결과 |
| GET | `/internal/docs` | Swagger (내부망에서만) |

응답 형식은 `app/mock.py`(예시 결과)와 백엔드의 `AiPredictResult`를, 판정 규칙은 `app/pipeline.py` 맨 위 주석을 본다.

## 로컬 실행

레포 루트에서:

```bash
docker compose --profile ai up -d      # http://127.0.0.1:8000/internal/docs
```

| `.env` 값 | 동작 |
|---|---|
| `AI_MOCK=1` | 모델 없이 가짜 결과. `AI_MOCK_SCENARIO`로 normal / warning / danger / unanalyzed |
| `AI_MOCK=` (빈 값) | `AI_BUNDLE_DIR`의 번들로 실제 추론. 번들이 없으면 503 `bundle_not_loaded` |

테스트:

```bash
cd ai
pip install -r requirements.txt pytest httpx
pytest tests -q
```

## 데이터

데이터는 저장소에 올리지 않는다. 각자 받아서 로컬 `data/`에 둔다.

| 데이터 | 용도 | 받는 곳 |
|---|---|---|
| MetroPT-3 (`MetroPT3(AirCompressor).csv`) | 학습, 내부 평가 | [UCI](https://archive.ics.uci.edu/dataset/791/metropt+3+dataset) |
| MetroPT-2 | 외부 검증 전용 | Zenodo (Veloso 외, 2022). 받은 뒤 MD5 확인 |

## 모델 번들

| 번들 | 만든 곳 | 임계값 | 용도 |
|---|---|---|---|
| `lstm-ae-20261207-043739` | 학과 GPU 서버 | 0.8985 | **서비스**. 아날로그 7개 입력. 문서·발표의 모든 수치 기준 |
| `lstm-ae-20261126-205116` | 학과 GPU 서버 | 0.334 | 이전 정식 (디지털 포함 15개 입력). 12/07 교체 |
| `lstm-ae-local-*` | 로컬 PC (CPU) | 0.572 | 연동 테스트 전용. 수치 인용 금지 |

번들은 저장소에 올리지 않는다. S3 `bundles/` → EC2 `deploy/bundles/` → 컨테이너 `/bundles`(읽기 전용) 순서로 전달된다.

## 올리면 안 되는 것

원본·가공 데이터(`csv`, `npy`), 모델(`pt`, `tar.gz`), `processed*/`, `bundles*/`, `reports/`, 서버 주소·계정, 노트북 출력.