"""모델 번들 적재. 서버가 시작할 때 한 번만 읽는다.

번들 폴더 (학과 서버에서 만든 그대로):
  config.json         features, window_length, sampling_interval_sec, gap_sec, model{hidden, num_layers}
  normalization.json  analog, mean, std
  threshold.json      value
  model.pt            state_dict

BUNDLE_DIR 안에 config.json이 바로 있으면 그 폴더를, 버전 폴더가 여러 개면
BUNDLE_VERSION 으로 고른 폴더(없으면 이름순 마지막)를 쓴다.
"""
import json
import os
from dataclasses import dataclass
from pathlib import Path
from typing import Callable, List, Optional

import numpy as np

# 번들 형식이 다를 때 오류 메시지를 분명하게 내기 위한 필수 키
_REQUIRED = {
    "config.json": ["features", "window_length"],
    "normalization.json": ["analog", "mean", "std"],
    "threshold.json": ["value"],
}


# 서버 번들의 threshold.json에 val_q999 키가 없을 때 쓰는 값 (서버 번들 실측 0.0818)
DEFAULT_NORMAL_REF = 0.0818


class BundleError(Exception):
    pass


@dataclass
class Bundle:
    version: str
    features: List[str]
    analog_idx: List[int]
    mean: np.ndarray
    std: np.ndarray
    window: int
    interval_sec: float
    gap_sec: float
    threshold: float
    normal_ref: float   # 건강 지수 100점 기준 (val 평활 점수 상위 0.1%)
    # (n, window, features) 정규화된 윈도우 → (n, features) 센서별 평균 제곱 오차
    errors: Callable[[np.ndarray], np.ndarray]
    # 센서별 판정 임계값 (features 순서). sensor_thresholds.json이 없는 번들은 None → 센서별 판정 없음
    sensor_thresholds: Optional[np.ndarray] = None


def find_bundle_dir(root: str, version: Optional[str] = None) -> Path:
    base = Path(root)
    if (base / "config.json").is_file():
        return base
    if version:
        path = base / version
        if not (path / "config.json").is_file():
            raise BundleError("번들 {}이(가) {}에 없습니다".format(version, root))
        return path
    candidates = sorted(p for p in base.glob("*") if (p / "config.json").is_file())
    if not candidates:
        raise BundleError("{}에 번들이 없습니다".format(root))
    return candidates[-1]


def _read_json(path: Path, name: str) -> dict:
    file = path / name
    if not file.is_file():
        raise BundleError("{}이(가) 없습니다".format(file))
    data = json.loads(file.read_text(encoding="utf-8"))
    missing = [k for k in _REQUIRED.get(name, []) if k not in data]
    if missing:
        raise BundleError("{}에 키가 없습니다: {}".format(name, ", ".join(missing)))
    return data


def _ordered(values, names: List[str], key: str) -> np.ndarray:
    # 로컬 번들은 {센서: 값}, 리스트로 저장한 번들도 있어서 둘 다 받는다
    if isinstance(values, dict):
        missing = [n for n in names if n not in values]
        if missing:
            raise BundleError("normalization.json {}에 센서가 없습니다: {}".format(key, missing))
        values = [values[n] for n in names]
    arr = np.asarray(values, dtype=np.float32)
    if arr.shape != (len(names),):
        raise BundleError("normalization.json {} 길이가 analog와 다릅니다".format(key))
    return arr


def read_meta(path: Path):
    config = _read_json(path, "config.json")
    norm = _read_json(path, "normalization.json")
    thr = _read_json(path, "threshold.json")

    features = list(config["features"])
    analog = list(norm["analog"])
    unknown = [a for a in analog if a not in features]
    if unknown:
        raise BundleError("normalization.json의 analog가 features에 없습니다: {}".format(unknown))
    mean = _ordered(norm["mean"], analog, "mean")
    std = _ordered(norm["std"], analog, "std")
    std = np.where(std == 0, 1.0, std).astype(np.float32)
    return config, dict(
        version=path.name,
        features=features,
        analog_idx=[features.index(a) for a in analog],
        mean=mean,
        std=std,
        window=int(config["window_length"]),
        interval_sec=float(config.get("sampling_interval_sec", 10)),
        gap_sec=float(config.get("gap_sec", 60)),
        threshold=float(thr["value"]),
        normal_ref=float(thr.get("val_q999", DEFAULT_NORMAL_REF)),
        sensor_thresholds=_sensor_thresholds(path, features),
    )


def _sensor_thresholds(path: Path, features: List[str]) -> Optional[np.ndarray]:
    """sensor_thresholds.json: {"values": {센서: 값}}. 없으면 None (예전 번들)."""
    if not (path / "sensor_thresholds.json").is_file():
        return None
    data = _read_json(path, "sensor_thresholds.json")
    values = data.get("values")
    if not isinstance(values, dict):
        raise BundleError("sensor_thresholds.json의 values는 {센서: 값} 형식이어야 합니다")
    missing = [f for f in features if f not in values]
    if missing:
        raise BundleError("sensor_thresholds.json에 센서가 없습니다: {}".format(missing))
    return np.asarray([values[f] for f in features], dtype=np.float32)


def _torch_errors(path: Path, config: dict, n_features: int, window: int):
    import torch

    from app.model import LSTMAE

    model_cfg = config.get("model", {}) or {}
    model = LSTMAE(n_features=n_features,
                   hidden=int(model_cfg.get("hidden", 64)),
                   num_layers=int(model_cfg.get("num_layers", 1)),
                   window=window)
    state = torch.load(str(path / "model.pt"), map_location="cpu", weights_only=True)
    model.load_state_dict(state)
    model.eval()
    torch.set_num_threads(max(1, min(2, os.cpu_count() or 1)))

    def errors(windows: np.ndarray, batch: int = 1024) -> np.ndarray:
        out = []
        with torch.no_grad():
            for i in range(0, len(windows), batch):
                x = torch.from_numpy(windows[i:i + batch])
                out.append(((model(x) - x) ** 2).mean(dim=1).numpy())
        return np.concatenate(out) if out else np.zeros((0, n_features), dtype=np.float32)

    return errors


def load_bundle(root: str, version: Optional[str] = None) -> Bundle:
    path = find_bundle_dir(root, version)
    config, meta = read_meta(path)
    errors = _torch_errors(path, config, len(meta["features"]), meta["window"])
    return Bundle(errors=errors, **meta)
