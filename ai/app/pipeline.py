"""하루치 CSV → 분석 결과. 규칙은 docs의 AI 모델 명세 7.3을 따른다.

1. 행 간격이 gap_sec(60초)를 넘으면 연속 구간을 나눈다. 윈도우는 구간을 넘지 않는다.
2. 아날로그 센서만 z-score, 디지털은 그대로. 윈도우 60행, stride 1.
3. 윈도우 점수 = 센서별 평균 제곱 오차의 평균.
4. 평활 점수 = 구간 안에서 최근 360개 윈도우(1시간)의 중앙값. 180개 미만이면 판정 보류.
5. 센서 고정 = 윈도우 60행 동안 아날로그 7개(정규화 값)가 행마다 1e-6 넘게 변한 적이 없음. 경보에서 뺀다.
6. 경보 = 평활 점수 > 임계값 그리고 고정이 아님.
7. 이벤트 = 경보 사이 간격 30분 이내면 한 묶음. 경보 10분 미만인 묶음은 버린다.
"""
import io
from datetime import datetime, timezone
from typing import List

import numpy as np
import pandas as pd

from app.bundle import Bundle
from app.levels import event_level, health_index, level_for

SMOOTH_WINDOWS = 360
SMOOTH_MIN = 180
FROZEN_EPS = 1e-6
EVENT_GAP_SEC = 30 * 60
EVENT_MIN_MINUTES = 10.0
ANOMALY_MINUTES = 30.0
TOP_K = 3


class InputError(Exception):
    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code
        self.message = message


def _iso(t: np.datetime64) -> str:
    return pd.Timestamp(t).strftime("%Y-%m-%dT%H:%M:%SZ")


def load_frame(body: bytes, features: List[str]):
    df = pd.read_csv(io.BytesIO(body))
    df.columns = [str(c).strip() for c in df.columns]
    times = pd.to_datetime(df["timestamp"], utc=True).dt.tz_localize(None).to_numpy("datetime64[s]")
    try:
        values = df[features].apply(pd.to_numeric, errors="raise").to_numpy(dtype=np.float32)
    except (ValueError, TypeError):
        raise InputError("invalid_value", "센서 값에 숫자가 아닌 값이 있습니다")
    if np.isnan(values).any():
        raise InputError("invalid_value", "센서 값에 빈 칸이 있습니다")
    return times, values


def _windows(arr: np.ndarray, w: int) -> np.ndarray:
    # (n, f) → (n-w+1, w, f)
    view = np.lib.stride_tricks.sliding_window_view(arr, w, axis=0)
    return np.ascontiguousarray(view.transpose(0, 2, 1))


def analyze(body: bytes, bundle: Bundle) -> dict:
    times, raw = load_frame(body, bundle.features)
    n_points = len(times)
    w = bundle.window

    x = raw.copy()
    a = bundle.analog_idx
    x[:, a] = (x[:, a] - bundle.mean) / bundle.std

    # 연속 구간 나누기
    gaps = np.diff(times).astype("timedelta64[s]").astype(np.int64)
    cuts = np.where(gaps > bundle.gap_sec)[0] + 1
    bounds = np.split(np.arange(n_points), cuts)

    end_times, scores, errs, frozen, smoothed = [], [], [], [], []
    for idx in bounds:
        if len(idx) < w:
            continue
        seg_x = x[idx[0]:idx[-1] + 1]
        win = _windows(seg_x, w)
        e = bundle.errors(win)
        s = e.mean(axis=1)
        # 센서 고정: 윈도우 60행 내내 아날로그(정규화 값)가 한 번도 안 변함 (노트북 04와 같은 방식)
        changed = (np.abs(np.diff(seg_x[:, a], axis=0)) > FROZEN_EPS).any(axis=1)
        cc = np.concatenate([[0], np.cumsum(changed)])
        starts = np.arange(len(win))
        fz = (cc[starts + w - 1] - cc[starts]) == 0
        sm = pd.Series(s).rolling(SMOOTH_WINDOWS, min_periods=SMOOTH_MIN).median().to_numpy()

        end_times.append(times[idx[0] + w - 1: idx[-1] + 1])
        scores.append(s)
        errs.append(e)
        frozen.append(fz)
        smoothed.append(sm)

    base = {
        "bundle_version": bundle.version,
        "start": _iso(times[0]),
        "end": _iso(times[-1]),
        "n_points": n_points,
        "threshold": bundle.threshold,
    }
    if not scores:
        return _unanalyzed(base, "insufficient_data", 0.0, 0.0)

    t = np.concatenate(end_times)
    e = np.concatenate(errs)
    fz = np.concatenate(frozen)
    sm = np.concatenate(smoothed)

    judged = ~np.isnan(sm)
    usable = judged & ~fz
    alarm = usable & (sm > bundle.threshold)

    step_h = bundle.interval_sec / 3600
    judged_h = float(judged.sum() * step_h)
    frozen_h = float((judged & fz).sum() * step_h)

    if judged.sum() == 0:
        return _unanalyzed(base, "insufficient_data", judged_h, frozen_h)
    if frozen_h >= judged_h / 2:
        return _unanalyzed(base, "sensor_frozen", judged_h, frozen_h)

    events = _events(t, alarm, sm, e, bundle)
    alarm_h = float(alarm.sum() * step_h)
    status = "anomaly" if alarm_h * 60 >= ANOMALY_MINUTES else "normal"
    peak = float(np.max(sm[usable])) if usable.any() else None

    base.update({
        "status": status,
        "level": level_for(alarm_h),
        "health_index": health_index(alarm_h, sm[usable], bundle.threshold, bundle.normal_ref),
        "data_status": "ok",
        "failure_reason": None,
        "judged_hours": round(judged_h, 2),
        "alarm_hours": round(alarm_h, 2),
        "frozen_hours": round(frozen_h, 2),
        "alarm_ratio": round(alarm_h / judged_h, 4) if judged_h else None,
        "peak_score": round(peak, 4) if peak is not None else None,
        "events": events,
        "scores": _minute_series(times[0], times[-1], t, np.where(judged, sm, np.nan)),
    })
    return base


def _unanalyzed(base: dict, reason: str, judged_h: float, frozen_h: float) -> dict:
    base.update({
        "status": reason,
        "level": "UNANALYZED",
        "health_index": None,
        "data_status": reason,
        "failure_reason": reason,
        "judged_hours": round(judged_h, 2),
        "alarm_hours": None,
        "frozen_hours": round(frozen_h, 2),
        "alarm_ratio": None,
        "peak_score": None,
        "events": [],
        "scores": None,
    })
    return base


def _events(t, alarm, sm, e, bundle: Bundle) -> list:
    idx = np.where(alarm)[0]
    if len(idx) == 0:
        return []
    secs = t[idx].astype(np.int64)
    breaks = np.where(np.diff(secs) > EVENT_GAP_SEC)[0] + 1
    events = []
    for group in np.split(idx, breaks):
        minutes = len(group) * bundle.interval_sec / 60
        if minutes < EVENT_MIN_MINUTES:
            continue
        sensor_err = e[group].sum(axis=0)
        total = float(sensor_err.sum()) or 1.0
        order = np.argsort(-sensor_err)[:TOP_K]
        events.append({
            "start": _iso(t[group[0]]),
            "end": _iso(t[group[-1]]),
            "alarm_minutes": round(minutes, 1),
            "peak_score": round(float(sm[group].max()), 4),
            "level": event_level(minutes),
            "top_sensors": [
                {"sensor": bundle.features[i], "share_pct": round(float(sensor_err[i]) / total * 100, 1)}
                for i in order
            ],
        })
    return events


def _minute_series(start, end, t, values) -> dict:
    """그래프용 1분 간격 시계열. 분마다 평활 점수의 최댓값, 판정 보류 구간은 null."""
    m0 = start.astype("datetime64[m]")
    m1 = end.astype("datetime64[m]")
    n = int((m1 - m0).astype(np.int64)) + 1
    bucket = (t.astype("datetime64[m]") - m0).astype(np.int64)
    out = np.full(n, np.nan)
    ok = ~np.isnan(values)
    if ok.any():
        np.fmax.at(out, bucket[ok], values[ok])
    stamps = [_iso(m0 + np.timedelta64(i, "m")) for i in range(n)]
    vals = [None if np.isnan(v) else round(float(v), 4) for v in out]
    return {"interval_sec": 60, "timestamps": stamps, "values": vals}
