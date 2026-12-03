"""하루 단위 등급과 건강 지수. 경보 '시간'으로 나눈다.

| 경보 합계      | 등급       | 건강 지수                                   |
| 30분 미만      | NORMAL     | 100~65 (평활 점수 상위 30분 지점을 로그 보간) |
| 30분 ~ 3시간   | WARNING    | 65 → 40 (시간에 비례)                      |
| 3시간 이상     | DANGER     | 40 → 0 (24시간에서 0)                      |
| 고정·데이터 부족 | UNANALYZED | null                                       |

30분: 기존 하루 이상 판정 규칙과 같다.
3시간: 정식 번들 daily.csv 조정 구간(4/11~5/24)으로 확인. 정상일 최대 1.44시간, 고장일 23.15시간.
24시간: 정의(하루 종일 경보면 0점). 등급에는 영향 없음.
"""
import math
from typing import Optional

import numpy as np

WARNING_HOURS = 0.5
DANGER_HOURS = 3.0
ZERO_HOURS = 24.0        # 하루 종일 경보면 0점
TOP_WINDOWS = 180        # 30분 = 180 윈도우 (10초 간격)


def level_for(alarm_hours: float) -> str:
    if alarm_hours >= DANGER_HOURS:
        return "DANGER"
    if alarm_hours >= WARNING_HOURS:
        return "WARNING"
    return "NORMAL"


def event_level(alarm_minutes: float) -> str:
    return level_for(alarm_minutes / 60)


def _lerp(x, x0, x1, y0, y1):
    t = min(max((x - x0) / (x1 - x0), 0.0), 1.0)
    return y0 + (y1 - y0) * t


def health_index(alarm_hours: float, smoothed: np.ndarray, threshold: float, normal_ref: float) -> Optional[float]:
    """smoothed: 판정에 쓴 평활 점수 (고정 구간 제외). normal_ref: 100점 기준 (번들의 val_q999)."""
    if len(smoothed) == 0:
        return None
    if alarm_hours >= DANGER_HOURS:
        return round(_lerp(alarm_hours, DANGER_HOURS, ZERO_HOURS, 40.0, 0.0), 1)
    if alarm_hours >= WARNING_HOURS:
        return round(_lerp(alarm_hours, WARNING_HOURS, DANGER_HOURS, 65.0, 40.0), 1)

    k = min(TOP_WINDOWS, len(smoothed))
    x = float(np.partition(smoothed, -k)[-k])          # k번째로 큰 값
    x = max(x, 1e-12)
    lo, hi = math.log(normal_ref), math.log(threshold)
    return round(_lerp(math.log(x), lo, hi, 100.0, 65.0), 1)
