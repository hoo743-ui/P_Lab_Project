from datetime import datetime, timedelta

import pytest
from fastapi.testclient import TestClient

from app.csv_check import SENSORS
from app.main import app

client = TestClient(app)
CSV = {"Content-Type": "text/csv"}


def make_csv(hours=24.0, interval_sec=10, start="2020-06-05 00:00:00", drop=None):
    cols = ["", "timestamp"] + [c for c in SENSORS if c != drop]
    t0 = datetime.fromisoformat(start)
    rows = [",".join(cols)]
    for i in range(int(hours * 3600 / interval_sec)):
        t = t0 + timedelta(seconds=i * interval_sec)
        rows.append(",".join([str(i), t.strftime("%Y-%m-%d %H:%M:%S")] + ["0.5"] * (len(cols) - 2)))
    return "\n".join(rows).encode()


@pytest.fixture
def mock_on(monkeypatch):
    monkeypatch.setenv("AI_MOCK", "1")
    monkeypatch.delenv("INTERNAL_TOKEN", raising=False)
    monkeypatch.delenv("AI_MOCK_SCENARIO", raising=False)


def test_warning_by_default(mock_on):
    res = client.post("/internal/predict", content=make_csv(), headers=CSV)
    assert res.status_code == 200
    data = res.json()["data"]
    assert data["level"] == "WARNING"
    assert data["start"] == "2020-06-05T00:00:00Z"
    assert data["n_points"] == 8640
    assert len(data["events"]) == 1
    assert len(data["events"][0]["top_sensors"]) == 3
    assert data["scores"]["interval_sec"] == 60
    assert len(data["scores"]["timestamps"]) == len(data["scores"]["values"])


@pytest.mark.parametrize("scenario,level,n_events", [
    ("normal", "NORMAL", 0), ("danger", "DANGER", 1), ("unanalyzed", "UNANALYZED", 0)])
def test_scenario_header(mock_on, scenario, level, n_events):
    res = client.post("/internal/predict", content=make_csv(),
                      headers={**CSV, "X-Mock-Scenario": scenario})
    data = res.json()["data"]
    assert data["level"] == level
    assert len(data["events"]) == n_events


def test_short_data_is_insufficient(mock_on):
    data = client.post("/internal/predict", content=make_csv(hours=0.5), headers=CSV).json()["data"]
    assert data["status"] == "insufficient_data"
    assert data["health_index"] is None


def test_missing_column(mock_on):
    res = client.post("/internal/predict", content=make_csv(drop="TP2"), headers=CSV)
    assert res.status_code == 400
    assert res.json()["error"]["code"] == "missing_columns"


def test_bad_interval(mock_on):
    res = client.post("/internal/predict", content=make_csv(interval_sec=120), headers=CSV)
    assert res.json()["error"]["code"] == "invalid_interval"


def test_empty_body(mock_on):
    res = client.post("/internal/predict", content=b"", headers=CSV)
    assert res.status_code == 400
    assert res.json()["error"]["code"] == "empty_body"


def test_wrong_content_type(mock_on):
    res = client.post("/internal/predict", content=make_csv(), headers={"Content-Type": "application/json"})
    assert res.status_code == 415


def test_token_required(mock_on, monkeypatch):
    monkeypatch.setenv("INTERNAL_TOKEN", "secret")
    assert client.post("/internal/predict", content=make_csv(), headers=CSV).status_code == 401
    ok = client.post("/internal/predict", content=make_csv(),
                     headers={**CSV, "X-Internal-Token": "secret"})
    assert ok.status_code == 200


def test_without_mock_bundle_not_loaded(monkeypatch):
    monkeypatch.delenv("AI_MOCK", raising=False)
    monkeypatch.delenv("INTERNAL_TOKEN", raising=False)
    app.state.bundle = None
    res = client.post("/internal/predict", content=make_csv(), headers=CSV)
    assert res.status_code == 503
    assert res.json()["error"]["code"] == "bundle_not_loaded"



def test_sensors_are_analog_only(mock_on):
    res = client.post("/internal/predict", content=make_csv(), headers=CSV)
    names = [x["sensor"] for x in res.json()["data"]["sensor_results"]]
    assert names == SENSORS[:7]


def test_analog_only_csv_passes(mock_on):
    # 디지털 8개 열이 없어도 아날로그 7개만 있으면 통과
    rows = [",".join(["timestamp"] + SENSORS[:7])]
    for i in range(8640):
        t = f"2020-06-05 {i // 360:02d}:{(i // 6) % 60:02d}:{(i % 6) * 10:02d}"
        rows.append(t + "," + ",".join(["1.0"] * 7))
    res = client.post("/internal/predict", content="\n".join(rows).encode(), headers=CSV)
    assert res.status_code == 200
    assert len(res.json()["data"]["sensor_results"]) == 7


def test_unanalyzed_sensor_results_carry_reason(mock_on):
    res = client.post("/internal/predict", content=make_csv(), headers={**CSV, "X-Mock-Scenario": "unanalyzed"})
    rows = res.json()["data"]["sensor_results"]
    assert [x["sensor"] for x in rows] == SENSORS[:7]
    assert {x["status"] for x in rows} == {"unanalyzed"}
    assert {x["failure_reason"] for x in rows} == {"sensor_frozen"}
