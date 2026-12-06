"""원본 CSV를 하루씩 서비스 코드(app.pipeline)로 분석해 daily.csv를 만든다. 로컬 PC(CPU)에서 실행.

check_bounds.py의 입력이 된다. 번들 두 개를 같은 스크립트로 돌려야 결과를 비교할 수 있다.
실행 (ai/ 폴더에서):
  python training/daily_eval.py <원본 CSV> <번들 루트> <버전> <출력 CSV>
"""
import sys

import pandas as pd

from app.bundle import load_bundle
from app.pipeline import analyze

START = "2020-04-11"                     # 조정 구간 시작. 그 전은 학습·val
FAIL = {"2020-04-18", "2020-05-30", "2020-06-05", "2020-06-06", "2020-06-07", "2020-07-15"}
BOUNDARY = {"2020-05-29"}                # 고장 2가 23:30에 시작. 미탐으로 세지 않음


def main(src: str, root: str, version: str, out: str) -> None:
    b = load_bundle(root, version)
    df = pd.read_csv(src)
    df["timestamp"] = pd.to_datetime(df["timestamp"])
    cols = ["timestamp"] + b.features
    rows = []
    for day, g in df.groupby(df["timestamp"].dt.date):
        d = str(day)
        if d < START:
            continue
        r = analyze(g[cols].to_csv(index=False).encode(), b)
        sensors = r.get("sensors") or []
        rows.append({
            "date": d,
            "kind": "failure" if d in FAIL else ("boundary" if d in BOUNDARY else "normal"),
            "status": r["status"],
            "level": r["level"],
            "judged_hours": r.get("judged_hours") or 0,
            "alarm_hours": r.get("alarm_hours") or 0,
            "anomaly_sensors": " ".join(s["sensor"] for s in sensors if s["status"] == "ANOMALY"),
        })
    d = pd.DataFrame(rows)
    d.to_csv(out, index=False)

    fin = d[d["date"] >= "2020-05-25"]
    print(out, len(d), "days | bundle", b.version)
    for k in ["normal", "failure"]:
        s = fin[(fin["kind"] == k) & (fin["level"] != "UNANALYZED")]
        print(" 최종 평가", k, len(s), "일 →", s["level"].value_counts().to_dict())
    f = d[d["kind"] == "failure"]
    print("\n고장일 이상 센서")
    print(f[["date", "level", "alarm_hours", "anomaly_sensors"]].to_string(index=False))
    n = fin[(fin["kind"] == "normal") & (fin["anomaly_sensors"].fillna("") != "")]
    print("\n최종 평가 정상일 중 이상 센서가 나온 날:", len(n))
    if len(n):
        print(n[["date", "level", "alarm_hours", "anomaly_sensors"]].to_string(index=False))


if __name__ == "__main__":
    main(*sys.argv[1:5])
