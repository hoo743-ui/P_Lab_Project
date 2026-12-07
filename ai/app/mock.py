"""AI_MOCK=1 일 때 쓰는 가짜 분석 결과. 응답 형식은 실제 추론과 같다.

시나리오: normal, warning(기본), danger, unanalyzed
- 서버 전체: 환경변수 AI_MOCK_SCENARIO
- 요청 하나만: 헤더 X-Mock-Scenario
CSV가 1시간 미만이면 시나리오와 상관없이 insufficient_data 를 준다.
"""
import math
from datetime import datetime, timedelta
from typing import Optional

from app.csv_check import ANALOG, CsvInfo

SCENARIOS = ("normal", "warning", "danger", "unanalyzed")
THRESHOLD = 0.33397
MIN_JUDGE_HOURS = 1.0

# 시나리오별 고정 값: (상태, 등급, 건강 지수, 이상 구간 길이(분), 최고 점수)
_PRESET = {
    "normal": ("normal", "NORMAL", 88.0, 0, 0.21),
    "warning": ("anomaly", "WARNING", 52.0, 90, 0.82),
    "danger": ("anomaly", "DANGER", 36.2, 300, 1.80),
}
# 이상 구간에서 센서 임계값을 넘은 센서 (센서별 판정 예시)
_ANOMALY_SENSORS = ["Oil_temperature", "Motor_current"]

_TOP_SENSORS = [
    {"sensor": "Oil_temperature", "share_pct": 41.2},
    {"sensor": "Motor_current", "share_pct": 27.5},
    {"sensor": "TP2", "share_pct": 13.1},
]


def _iso(t: datetime) -> str:
    return t.strftime("%Y-%m-%dT%H:%M:%SZ")


def _base(info: CsvInfo) -> dict:
    return {
        "bundle_version": "mock",
        "start": _iso(info.start),
        "end": _iso(info.end),
        "n_points": info.n_rows,
        "threshold": THRESHOLD,
    }


def _unanalyzed(info: CsvInfo, reason: str, judged_hours: float) -> dict:
    result = _base(info)
    result.update({
        "status": reason,
        "level": "UNANALYZED",
        "health_index": None,
        "data_status": reason,
        "failure_reason": reason,
        "judged_hours": round(judged_hours, 2),
        "alarm_hours": None,
        "frozen_hours": round(judged_hours, 2) if reason == "sensor_frozen" else 0.0,
        "alarm_ratio": None,
        "peak_score": None,
        "events": [],
        "sensor_results": [{"sensor": n, "status": "unanalyzed", "alarm_minutes": None,
                            "failure_reason": reason} for n in ANALOG],
        "scores": None,
    })
    return result


def _sensors(event_min: float) -> list:
    """센서 7개 하루 판정. 이상 구간이 있으면 _ANOMALY_SENSORS가 구간 전체 동안 넘은 것으로 둔다."""
    out = []
    for name in ANALOG:
        m = float(event_min) if name in _ANOMALY_SENSORS else 0.0
        out.append({"sensor": name, "status": "anomaly" if m >= 30 else "normal",
                    "alarm_minutes": round(m, 1), "failure_reason": None})
    return out


def build_result(info: CsvInfo, scenario: Optional[str] = None) -> dict:
    scenario = scenario if scenario in SCENARIOS else "warning"
    span_hours = (info.end - info.start).total_seconds() / 3600

    if span_hours < MIN_JUDGE_HOURS:
        return _unanalyzed(info, "insufficient_data", span_hours)
    if scenario == "unanalyzed":
        return _unanalyzed(info, "sensor_frozen", span_hours)

    status, level, health, event_min, peak = _PRESET[scenario]

    # 이상 구간: 데이터 시작 8시간 뒤부터 (데이터가 짧으면 앞쪽으로 당김)
    events = []
    if event_min:
        ev_start = info.start + timedelta(hours=min(8.0, span_hours / 3))
        ev_end = min(ev_start + timedelta(minutes=event_min), info.end)
        minutes = round((ev_end - ev_start).total_seconds() / 60, 1)
        events.append({
            "start": _iso(ev_start),
            "end": _iso(ev_end),
            "alarm_minutes": minutes,
            "peak_score": peak,
            "level": "DANGER" if minutes >= 180 else "WARNING",
            "top_sensors": _TOP_SENSORS,
            "sensors": [{"sensor": n, "alarm_minutes": minutes} for n in _ANOMALY_SENSORS],
        })

    # 점수 시계열: 1분 간격. 평소 0.1 근처, 이상 구간에서는 임계값 위로 올라간다.
    timestamps, values = [], []
    t = info.start
    i = 0
    while t <= info.end:
        v = 0.12 + 0.03 * math.sin(i / 37.0)
        for ev in events:
            ev_s = datetime.strptime(ev["start"], "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=t.tzinfo)
            ev_e = datetime.strptime(ev["end"], "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=t.tzinfo)
            if ev_s <= t <= ev_e:
                pos = (t - ev_s).total_seconds() / max((ev_e - ev_s).total_seconds(), 1)
                v = THRESHOLD + (peak - THRESHOLD) * math.sin(math.pi * pos) + 0.01
        timestamps.append(_iso(t))
        values.append(round(v, 4))
        t += timedelta(minutes=1)
        i += 1

    alarm_hours = round(sum(e["alarm_minutes"] for e in events) / 60, 2)
    result = _base(info)
    result.update({
        "status": status,
        "level": level,
        "health_index": health,
        "data_status": "ok",
        "failure_reason": None,
        "judged_hours": round(span_hours, 2),
        "alarm_hours": alarm_hours,
        "frozen_hours": 0.0,
        "alarm_ratio": round(alarm_hours / span_hours, 4) if span_hours else 0.0,
        "peak_score": max(values) if values else None,
        "events": events,
        "sensor_results": _sensors(events[0]["alarm_minutes"] if events else 0),
        "scores": {"interval_sec": 60, "timestamps": timestamps, "values": values},
    })
    return result
