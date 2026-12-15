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
| 6 | `check_bounds.py` | `reports/daily.csv` | 등급 경계 검증표 | 로컬 PC | 있음 |

## 아날로그 7개 번들 (12/07 결정: 업로드 CSV와 모델 입력에서 디지털 제외)

| 순서 | 파일 | 입력 | 출력 | 실행 위치 |
|---|---|---|---|---|
| A1 | `make_a7.py` | `processed/` | `processed_a7/` (X 열 15 → 7) | GPU 서버 |
| A2 | `train.py`, `calibrate.py` 복사본 (`D = "processed_a7"`, calibrate의 출력용 `cols`에서 COMP 제외) | `processed_a7/` | 7개 번들 | GPU 서버 |
| A3 | `sensor_thresholds.py` | 원본 CSV(val 04-01~04-10), 번들 | `sensor_thresholds.json` + `.tar.gz` 다시 묶기 | 로컬 PC |
| A4 | `daily_eval.py` | 원본 CSV, 번들 | `daily.csv` (+ 고장일 이상 센서) | 로컬 PC |
| A5 | `check_bounds.py` | A4의 `daily.csv` | 등급 경계 검증표 | 로컬 PC |
| A6 | `baseline_compare.py` | `processed_a7/` 또는 원본 CSV | 베이스라인 비교표, `baseline_daily.csv` | GPU 서버 (CPU만 사용) |
| A7 | `eval_pt3_pt2.py` | `processed_a7/`, MetroPT-2 10초 CSV, 번들 | `daily_lstm7_pt3.csv`, `daily_lstm7_pt2.csv`, 등급 기준 분리도 | GPU 서버 |

센서별 판정: 센서 오차도 1시간 중앙값으로 평활하고, 설비 경보 중에 센서 임계값(val 상위 0.1%)을 넘은 시간이 하루 30분 이상이면 그 센서를 ANOMALY로 둔다. 번들에 `sensor_thresholds.json`이 없으면 응답의 `sensors`는 null이다.

전처리 결과 파일: `X.npy`, `label.npy`, `timestamp.npy`, `starts_{train,val,test}.npy`, `y_test.npy`, `meta.json`.

## 베이스라인 비교 (2026-12-15, 학과 서버 `processed_a7/`)

LSTM-AE와 같은 판정 규칙(같은 분할, train 통계 z-score, 60초 간격 구간 분리, 1시간 이동 중앙값, 센서 고정 제외, 같은 임계값 식, 등급 30분·3시간)으로 세 방법을 돌렸다. 다른 점은 윈도우(60행) 대신 행 단위로 점수를 매긴다는 것 하나다.
DV_pressure 규칙은 점수가 0 이상이어야 임계값 식이 성립하므로 train 최솟값만큼 이동했다.

최종 평가 구간(05-25~09-01):

| 방법 | 고장일 탐지 | 정상일 주의 | 정상일 위험 | 행 단위 정밀도 / 재현율 | 행 단위 오경보율 |
|---|---|---|---|---|---|
| LSTM-AE (`lstm-ae-20261207-043739`) | 4/5 | 5/89 | 0 | 0.885 / 0.923 | 0.38% (윈도우) |
| DV_pressure 단순 규칙 | 4/5 | 3/89 | 0 | 0.944 / 0.919 | 0.18% |
| PCA (k=4, 분산 90%) | 5/5 | 4/89 | 0 | 0.892 / 0.964 | 0.38% |
| Isolation Forest | 5/5 | 6/89 | 0 | 0.847 / 0.991 | 0.59% |

- 네 방법 모두 고장 1(04-18, 조정 구간)과 고장 2·3을 위험으로 판정했고, 정상일을 위험으로 판정한 경우는 없다.
- 차이는 07-15 하루다. PCA와 Isolation Forest는 잡았고 LSTM-AE와 DV_pressure 규칙은 놓쳤다 (디지털 신호를 뺀 대가로 본다).
- 고장일이 5일뿐이라 하루 차이는 유의한 차이가 아니다. **MetroPT-3에서는 LSTM-AE가 단순한 방법보다 낫다는 근거가 없다.** 성능은 모델보다 판정 규칙(평활·임계값·경보 시간)이 크게 좌우했다. 차이는 아래 MetroPT-2 외부 검증에서 났다.
- 정상일은 서비스 판정 기준 89일(정상 84, 주의 5)이다. 판정 시간이 30분 미만인 하루를 빼면 88일(정상 83, 주의 5)이다.

## MetroPT-2 외부 검증 (2026-12-15, 학과 서버, A7)

MetroPT-2는 학습·임계값 조정에 쓰지 않았다. 서비스 번들(`lstm-ae-20261207-043739`, 임계값 0.8985)과 판정 규칙을 그대로 한 번만 적용했고, 정규화도 MetroPT-3 train 통계를 썼다. 고장은 공기 누출(2022-06-04)과 오일 누출(2022-07-11~14) 2건이다.

| 방법 | 고장 건 | 고장일 (5일) | 정상일 |
|---|---|---|---|
| LSTM-AE | 2/2 | 3/5 (06-04 위험 4.10h, 07-11 주의 1.74h, 07-13 주의 2.19h) | 87일 모두 정상 (경보 0시간) |
| PCA (k=4, 12/07 같은 판정 규칙) | 0/2 | 0/5 | 전 기간 경보 0시간 |

- 두 방법 모두 정상일 경보가 0이다. MetroPT-3 임계값이 이 설비에는 보수적으로 옮겨졌고, 그 조건에서 LSTM-AE만 고장 때 임계값을 넘었다.
- 오일 누출 07-12(0.39h), 07-14(0h)는 놓쳤다. 고장 2건이라 통계적 우열은 아니다.
- 결정: 서비스 모델은 LSTM-AE를 유지한다. 새 설비에는 그 설비의 정상 데이터로 임계값을 다시 맞춘다.

등급 기준 비교 (MetroPT-3 경계일·의심일 제외 + MetroPT-2, 경보 30분 이상인 16일: 고장일 8, 그 외 8):

| 기준 | 분리도 | 고장일 | 그 외 |
|---|---|---|---|
| 하루 경보 시간 (채택) | 0.984 | 1.74 ~ 23.15h | 0.59 ~ 1.79h |
| 강도 (상위 30분 지점) | 0.672 | | |
| 최고점 | 0.672 | 1.17 ~ 40.84 | 1.75 ~ 14.20 |

분리도는 고장일 하나와 그 외 날 하나를 골랐을 때 고장일 값이 더 큰 비율이다. 임계값 입력값(`threshold.json`): val 상위 0.1% 0.1513, 고장 1 평활 점수 중앙값 5.3341.

실행: `CUDA_VISIBLE_DEVICES=1 python -u training/eval_pt3_pt2.py processed_a7 MetroPT2_10s.csv bundles/lstm-ae-20261207-043739` (MetroPT-2 원본 1초 데이터를 10초로 줄인 CSV, `timestamp` + 아날로그 7열).

실행: `CUDA_VISIBLE_DEVICES="" python training/baseline_compare.py <processed_a7 폴더 또는 원본 CSV>` (scikit-learn 필요. 서비스 이미지에는 넣지 않으며 학과 서버 공용 환경의 1.3.2를 썼다).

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
## 서버 정본에 대해

- `train.py`, `calibrate.py`는 번들 `lstm-ae-20261126-205116`을 만든 서버 파일을 고치지 않고 올렸다. 그래서 `LSTMAE` 클래스가 스크립트 안에 따로 들어 있다(구조는 `app/model.py`와 같다).
- `calibrate.py`의 평활 구간 분리는 윈도우 끝 시각 간격 120초, 추론(`app/pipeline.py`)은 행 간격 60초 기준이다. 재는 대상이 달라 추론과 test에서는 같은 곳에서 나뉜다.
- 2026-12-04 레포 추론 코드로 6/5 하루치를 돌려 서버 결과와 비교했다. 판정 값은 모두 같고 `peak_score`만 1.8001 / 1.8003으로 다르다(GPU와 CPU 연산 차이).