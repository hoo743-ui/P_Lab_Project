# training

번들을 만드는 코드. 위에서부터 순서대로 돌리면 번들이 나온다.

> 학습 스크립트(`train.py`, `calibrate.py`)의 정본은 학과 GPU 서버에 있다.
> 서버 접속이 복구되면 그대로 가져와 이 폴더에 올린다. 로컬에서 다시 쓴 코드를 먼저 올리지 않는다.

## 실행 순서

| 순서 | 파일 | 입력 | 출력 | 실행 위치 | 상태 |
|---|---|---|---|---|---|
| 1 | `preprocess_metropt3.py` | `data/MetroPT3(AirCompressor).csv` | `processed/` | 로컬 PC | 노트북 01 → 스크립트로 옮길 예정 |
| 2 | `preprocess_metropt2.py` | MetroPT-2 원본 | `processed_v2/` | 로컬 PC | 노트북 02 → 스크립트로 옮길 예정 |
| 3 | `train.py` | `processed/` | `bundles/<버전>/model.pt` | GPU 서버 | 서버 복구 후 업로드 |
| 4 | `calibrate.py` | 번들, `processed/` | `threshold.json`, `config.json`, `metrics.json`, `.tar.gz` | GPU 서버 | 서버 복구 후 업로드 |
| 5 | `evaluate.py` | 번들, `processed*/` | `reports/` | 로컬 PC | 예정 |
| 6 | `check_bounds.py` | `reports/daily.csv` | 등급 경계 검증표 | 로컬 PC | 예정 |

전처리 결과 파일: `X.npy`, `label.npy`, `timestamp.npy`, `starts_{train,val,test}.npy`, `y_test.npy`, `meta.json`.

## 고정한 설정

| 항목 | 값 |
|---|---|
| 분할 | train 02-01~03-31 / val 04-01~04-10 / 조정 04-11~05-24 / 최종 평가 05-25~09-01 |
| 정규화 | 아날로그 7개 z-score (train 통계만), 디지털 8개 그대로 |
| 윈도우 | 60행, stride train·val 5 / test 1, 60초 넘는 간격에서 구간 분리 |
| 모델 | `app/model.py`의 `LSTMAE` (15 → 64 → 15) |
| 학습 | Adam 1e-3, batch 256, 최대 50에폭, patience 5, seed 0 |
| 임계값 | √(val 평활 점수 상위 0.1% × 조정 구간 고장 1 중앙값) |

누수 점검 4건(train·val에 고장 없음, 시간 순 분할, train 통계만 사용, 경계를 넘는 윈도우 없음)은 전처리 단계에서 assert로 확인한다.

## 학과 GPU 서버 규칙

- 가상환경을 만들지 않는다. 패키지를 설치하거나 업그레이드하지 않는다.
- 서버의 `transformers`가 torch 2.1.2와 충돌한다. 스크립트 맨 위에서 `import torch` 전에 `sys.modules["transformers"] = None`을 둔다.
- 데이터, 번들, 결과는 서버 작업 폴더에 둔다. 저장소에 커밋하지 않는다.
- 서버에서 GitHub로 직접 push하지 않는다. 파일을 PC로 받아서 PR로 올린다.
- 서버 주소와 계정은 이 저장소에 적지 않는다 (팀 노션 참고).

## 서버 환경 (2026-11-26 실측)

Python 3.9.21, PyTorch 2.1.2+cu121, NumPy 1.26.2, GPU RTX 4500 Ada.