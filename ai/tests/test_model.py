"""실제 torch 모델로 번들 적재 → 추론. CI(torch 설치됨)에서 돈다."""
import json

import pytest

torch = pytest.importorskip("torch")

from app.bundle import load_bundle          # noqa: E402
from app.csv_check import SENSORS           # noqa: E402
from app.model import LSTMAE                # noqa: E402
from app.pipeline import analyze            # noqa: E402
from tests.test_pipeline import make_csv    # noqa: E402


def write_bundle(root):
    path = root / "lstm-ae-test"
    path.mkdir()
    torch.manual_seed(0)
    torch.save(LSTMAE(15, 64, 1, 60).state_dict(), str(path / "model.pt"))
    analog = SENSORS[:7]
    (path / "config.json").write_text(json.dumps({
        "features": SENSORS, "window_length": 60, "sampling_interval_sec": 10, "gap_sec": 60,
        "model": {"n_features": 15, "hidden": 64, "num_layers": 1}}))
    (path / "normalization.json").write_text(json.dumps({
        "analog": analog, "mean": {a: 0.0 for a in analog}, "std": {a: 1.0 for a in analog}}))
    (path / "threshold.json").write_text(json.dumps({"value": 0.33, "val_q999": 0.08}))
    return path


def test_load_and_analyze(tmp_path):
    write_bundle(tmp_path)
    bundle = load_bundle(str(tmp_path))
    assert bundle.version == "lstm-ae-test"
    r = analyze(make_csv(hours=3), bundle)
    assert r["bundle_version"] == "lstm-ae-test"
    assert r["n_points"] == 1080
    assert r["status"] in ("normal", "anomaly")
