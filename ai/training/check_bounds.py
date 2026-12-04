"""등급 경계(30분 / 3시간) 검증. 서버 reports/daily.csv를 입력으로 쓴다.

판단 기준(숫자를 보기 전에 정함):
  조정 구간(4/11~5/24) 정상일 중 하루 경보 3시간 이상이 0일이고, 고장일이 3시간 이상이면 확정.
최종 평가 구간(5/25~9/1)은 경계를 정하는 데 쓰지 않고 결과만 확인한다.

실행: python check_bounds.py reports/daily.csv
"""
import sys

import pandas as pd

WARNING_H, DANGER_H = 0.5, 3.0
TUNE = ("2020-04-11", "2020-05-24")
FINAL_START = "2020-05-25"
# 라벨은 없지만 고장과 같은 센서 패턴이 나온 날. 판단에서 뺀다.
SUSPECT = pd.to_datetime(["2020-04-12", "2020-05-13", "2020-05-19", "2020-05-20"])


def level(h):
    return "DANGER" if h >= DANGER_H else ("WARNING" if h >= WARNING_H else "NORMAL")


def classify(r):
    if r["kind"] != "normal":
        return "failure"
    if r["status"] in ("sensor_frozen", "insufficient_data") or r["judged_hours"] < 0.5:
        return "unanalyzed"
    if r["date"] in SUSPECT:
        return "suspect"
    return "normal"


def main(path):
    d = pd.read_csv(path, parse_dates=["date"])
    d["group"] = d.apply(classify, axis=1)

    t = d[(d["date"] >= TUNE[0]) & (d["date"] <= TUNE[1])]
    n = t[t["group"] == "normal"]
    f = t[t["group"] == "failure"]
    print("조정 구간 분류:", t["group"].value_counts().to_dict())
    print("정상일 %d일 | 최대 %.2f시간 | 30분 이상 %d일 | 3시간 이상 %d일"
          % (len(n), n["alarm_hours"].max(), (n["alarm_hours"] >= WARNING_H).sum(), (n["alarm_hours"] >= DANGER_H).sum()))
    print(f[["date", "kind", "alarm_hours"]].to_string(index=False))

    ok = (n["alarm_hours"] >= DANGER_H).sum() == 0 and (f["alarm_hours"] >= DANGER_H).all()
    print("\n=> 3시간 경계:", "확정" if ok else "재검토 필요")

    fin = d[d["date"] >= FINAL_START]
    print("\n[참고] 최종 평가 구간 (경계 결정에 쓰지 않음)")
    for g in ["normal", "failure"]:
        s = fin[fin["group"] == g]
        print(" ", g, len(s), "일 →", s["alarm_hours"].apply(level).value_counts().to_dict())


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "reports/daily.csv")
