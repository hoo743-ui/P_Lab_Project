"""센서별 판정 임계값을 만들어 번들에 넣는다. 로컬 PC(CPU)에서 실행.

val 구간(04-01~04-10, 학습에 안 쓰고 고장 없음)을 하루씩 서비스와 같은 방식으로 분석하고,
센서별 평활 오차(1시간 중앙값)의 상위 0.1% 지점을 그 센서의 임계값으로 둔다.
결과: <번들>/sensor_thresholds.json, 그리고 <번들>.tar.gz 를 다시 만든다.

실행 (ai/ 폴더에서):
  python training/sensor_thresholds.py <MetroPT3 원본 CSV> <번들 폴더>
"""
import json
import sys
import tarfile
from pathlib import Path

import numpy as np
import pandas as pd

from app.bundle import load_bundle
from app.pipeline import score_frame

VAL = ("2020-04-01", "2020-04-10")
QUANTILE = 0.999


def main(src: str, bundle_dir: str) -> None:
    path = Path(bundle_dir)
    bundle = load_bundle(str(path))
    df = pd.read_csv(src)
    df["timestamp"] = pd.to_datetime(df["timestamp"])
    day = df["timestamp"].dt.strftime("%Y-%m-%d")
    df = df[(day >= VAL[0]) & (day <= VAL[1])]

    parts = []
    for _, g in df.groupby(df["timestamp"].dt.date):
        times = g["timestamp"].to_numpy("datetime64[s]")
        raw = g[bundle.features].to_numpy(np.float32)
        r = score_frame(times, raw, bundle, per_sensor=True)
        if r is None:
            continue
        ok = ~r["fz"] & ~np.isnan(r["sm"])
        parts.append(r["sms"][ok])
    sms = np.concatenate(parts)

    values = {f: float(np.quantile(sms[:, i], QUANTILE)) for i, f in enumerate(bundle.features)}
    out = {
        "method": "val 평활 센서 오차(1시간 중앙값)의 상위 0.1%. 설비 경보 중에 넘은 시간만 센다",
        "split": {"start": VAL[0], "end": VAL[1]},
        "quantile": QUANTILE,
        "n_windows": int(len(sms)),
        "values": values,
    }
    (path / "sensor_thresholds.json").write_text(json.dumps(out, indent=2, ensure_ascii=False), encoding="utf-8")

    tar_path = path.parent / (path.name + ".tar.gz")
    with tarfile.open(tar_path, "w:gz") as tar:
        tar.add(path, arcname=path.name)
    print(json.dumps(values, indent=2))
    print("저장:", path / "sensor_thresholds.json")
    print("S3 업로드용:", tar_path)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
