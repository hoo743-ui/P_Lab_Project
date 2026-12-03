"""판정 규칙 테스트. torch 없이 가짜 번들(오차 = 입력 제곱 평균)로 돌린다."""
from datetime import datetime, timedelta

import numpy as np
import pytest
from fastapi.testclient import TestClient

from app.bundle import Bundle
from app.csv_check import SENSORS
from app.levels import health_index, level_for
from app.main import app
from app.pipeline import analyze

ANALOG = SENSORS[:7]


def fake_bundle(threshold=0.33):
    def errors(windows):
        return (windows ** 2).mean(axis=1).astype(np.float32)          # 값이 크면 오차도 큼
    return Bundle(version="test-bundle", features=list(SENSORS), analog_idx=list(range(7)),
                  mean=np.zeros(7, np.float32), std=np.ones(7, np.float32),
                  window=60, interval_sec=10, gap_sec=60, threshold=threshold,
                  normal_ref=0.08, errors=errors)


def make_csv(hours=24.0, anomaly=None, frozen=False, gap=None, seed=0):
    """anomaly=(시작시, 끝시): 그 시간 동안 DV_pressure를 크게. frozen: 아날로그 값 고정."""
    rng = np.random.default_rng(seed)
    t0 = datetime(2020, 6, 5)
    rows = ["timestamp," + ",".join(SENSORS)]
    n = int(hours * 360)
    for i in range(n):
        t = t0 + timedelta(seconds=10 * i)
        if gap and gap[0] <= i / 360 < gap[1]:
            continue
        analog = np.zeros(7) if frozen else rng.normal(0, 0.1, 7)
        h = i / 360
        if anomaly and anomaly[0] <= h < anomaly[1]:
            analog[3] = 5.0 + rng.normal(0, 0.1)
        rows.append(t.strftime("%Y-%m-%d %H:%M:%S") + "," + ",".join(f"{v:.4f}" for v in analog) + ",0" * 8)
    return "\n".join(rows).encode()


def test_normal_day():
    r = analyze(make_csv(), fake_bundle())
    assert r["status"] == "normal" and r["level"] == "NORMAL"
    assert r["events"] == []
    assert 65 <= r["health_index"] <= 100
    assert r["n_points"] == 8640
    # 첫 30분은 평활 보류라 판정 시간이 24시간보다 짧다
    assert 23.0 < r["judged_hours"] < 24.0


def test_anomaly_event_and_top_sensor():
    r = analyze(make_csv(anomaly=(10, 14)), fake_bundle())
    assert r["status"] == "anomaly"
    assert r["level"] == "DANGER"                     # 경보 약 4시간 → 3시간 이상
    assert len(r["events"]) == 1
    ev = r["events"][0]
    assert ev["top_sensors"][0]["sensor"] == "DV_pressure"
    assert ev["start"].startswith("2020-06-05T10:") or ev["start"].startswith("2020-06-05T09:")
    assert ev["level"] == "DANGER"


def test_warning_band():
    r = analyze(make_csv(anomaly=(10, 11.5)), fake_bundle())
    assert r["level"] == "WARNING"
    assert 40 <= r["health_index"] <= 65


def test_short_alarm_is_dropped():
    # 평활(1시간 중앙값) 때문에 20분짜리 이상은 경보로 남지 않는다
    r = analyze(make_csv(anomaly=(10, 10.33)), fake_bundle())
    assert r["events"] == []
    assert r["status"] == "normal"


def test_frozen_day():
    r = analyze(make_csv(frozen=True), fake_bundle())
    assert r["status"] == "sensor_frozen"
    assert r["level"] == "UNANALYZED" and r["health_index"] is None


def test_too_short():
    r = analyze(make_csv(hours=0.4), fake_bundle())
    assert r["status"] == "insufficient_data"


def test_gap_splits_segments():
    # 2시간 빈 구간이 있어도 오류 없이 판정하고, 빈 구간은 판정 시간에서 빠진다
    r = analyze(make_csv(gap=(5, 7)), fake_bundle())
    assert r["status"] == "normal"
    assert r["judged_hours"] < 22.5


def test_scores_series_per_minute():
    r = analyze(make_csv(), fake_bundle())
    s = r["scores"]
    assert s["interval_sec"] == 60
    assert len(s["timestamps"]) == len(s["values"]) == 1440
    assert s["values"][0] is None                      # 첫 30분은 판정 보류


def test_levels():
    assert level_for(0.2) == "NORMAL" and level_for(1) == "WARNING" and level_for(5) == "DANGER"
    assert health_index(24, np.array([1.0]), 0.33, 0.08) == 0.0
    assert health_index(0, np.full(200, 0.08), 0.33, 0.08) == 100.0
    assert health_index(0, np.full(200, 0.33), 0.33, 0.08) == 65.0


def test_api_uses_bundle(monkeypatch):
    monkeypatch.delenv("AI_MOCK", raising=False)
    monkeypatch.delenv("INTERNAL_TOKEN", raising=False)
    client = TestClient(app)
    app.state.bundle = fake_bundle()
    res = client.post("/internal/predict", content=make_csv(anomaly=(10, 14)),
                      headers={"Content-Type": "text/csv"})
    assert res.status_code == 200
    assert res.json()["data"]["bundle_version"] == "test-bundle"
    app.state.bundle = None


def test_non_numeric_value(monkeypatch):
    body = make_csv(hours=2).replace(b",0,0,0", b",x,0,0", 1)
    from app.pipeline import InputError
    with pytest.raises(InputError):
        analyze(body, fake_bundle())
