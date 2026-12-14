"""베이스라인 비교: DV_pressure 단순 규칙 / PCA / Isolation Forest 를 LSTM-AE와 같은 하루 판정 규칙으로 돌린다.
같은 것: 분할(train 02-01~03-31, val 04-01~04-10, 조정 04-11~05-24, 최종 05-25~09-01), train 통계 z-score,
         60초 넘는 간격에서 구간 분리, 하루 CSV 단위, 1시간(360행) 이동 중앙값(최소 180), 센서 고정 제외,
         임계값 = √(val 평활 상위 0.1% × 고장 1(04-18) 평활 중앙값), 등급 NORMAL <0.5h / WARNING / DANGER ≥3h.
다른 것: 윈도우(60행) 대신 행 단위 점수.
실행 (CPU):
  python baseline_compare.py <MetroPT3 원본 CSV 또는 processed_a7 폴더> [LSTM daily.csv]
전처리 폴더의 X가 이미 train 통계로 정규화돼 있어도 결과는 같다 (train 기준 z-score를 한 번 더 해도 그대로).
"""
import sys
import numpy as np
import pandas as pd
from sklearn.decomposition import PCA
from sklearn.ensemble import IsolationForest

ANALOG = ["TP2", "TP3", "H1", "DV_pressure", "Reservoirs", "Oil_temperature", "Motor_current"]
STEP_H = 10 / 3600
FAULTS = [("2020-04-18 00:00", "2020-04-18 23:59"), ("2020-05-29 23:30", "2020-05-30 06:00"),
          ("2020-06-05 10:00", "2020-06-07 14:30"), ("2020-07-15 14:30", "2020-07-15 19:00")]
FAIL_DAYS = {"2020-04-18", "2020-05-30", "2020-06-05", "2020-06-06", "2020-06-07", "2020-07-15"}
BOUNDARY = {"2020-05-29"}


def level(h):
    return "NORMAL" if h < 0.5 else ("WARNING" if h < 3 else "DANGER")


def day_scores(t, z, score_fn):
    """하루치 → (평활 점수, 센서 고정) 행 단위. 서비스 pipeline과 같은 구간·평활·고정 규칙."""
    s = score_fn(z)
    sm = np.full(len(t), np.nan)
    fz = np.zeros(len(t), bool)
    cuts = np.where(np.diff(t).astype("timedelta64[s]").astype(np.int64) > 60)[0] + 1
    for idx in np.split(np.arange(len(t)), cuts):
        if len(idx) < 60:
            continue
        sm[idx] = pd.Series(s[idx]).rolling(360, min_periods=180).median().to_numpy()
        ch = (np.abs(np.diff(z[idx], axis=0)) > 1e-6).any(axis=1)
        cc = np.concatenate([[0], np.cumsum(ch)])
        k = np.arange(len(idx))
        lo = np.maximum(k - 59, 0)
        fz[idx] = (cc[k] - cc[lo] == 0) & (k >= 59)
    return sm, fz


def load(src):
    """원본 CSV 또는 전처리 폴더(processed_a7: X.npy + timestamp.npy + meta.json)."""
    import json, os
    if not os.path.isdir(src):
        df = pd.read_csv(src, usecols=["timestamp"] + ANALOG)
        df["timestamp"] = pd.to_datetime(df["timestamp"])
        return df
    meta = json.load(open(os.path.join(src, "meta.json"), encoding="utf-8"))
    cols = next((meta[k] for k in ("features", "columns", "sensors", "analog") if k in meta), ANALOG)
    X = np.load(os.path.join(src, "X.npy"))
    ts = np.load(os.path.join(src, "timestamp.npy"), allow_pickle=True)
    if ts.dtype.kind in "iu":
        unit = "ns" if ts.max() > 1e17 else "us" if ts.max() > 1e14 else "ms" if ts.max() > 1e11 else "s"
        ts = pd.to_datetime(ts, unit=unit)
    else:
        ts = pd.to_datetime(ts)
    print(f"전처리 폴더: X {X.shape}, 컬럼 {list(cols)}, 기간 {ts.min()} ~ {ts.max()}")
    assert X.ndim == 2 and X.shape[0] == len(ts) and X.shape[1] == len(cols), "X 모양이 (행, 센서)가 아님"
    df = pd.DataFrame(X.astype(np.float64), columns=list(cols))
    df["timestamp"] = ts
    return df[["timestamp"] + ANALOG]


def main(src, lstm_daily=None):
    df = load(src)
    df = df.sort_values("timestamp").reset_index(drop=True)
    t = df["timestamp"].to_numpy("datetime64[s]")
    x = df[ANALOG].to_numpy(np.float64)
    tr = (df["timestamp"] >= "2020-02-01") & (df["timestamp"] < "2020-04-01")
    mu, sd = x[tr].mean(0), x[tr].std(0, ddof=1)
    sd[sd == 0] = 1.0
    z = (x - mu) / sd

    pca = PCA().fit(z[tr])
    k = min(int(np.searchsorted(np.cumsum(pca.explained_variance_ratio_), 0.90) + 1), 6)   # 미리 정한 규칙: 분산 90%, 최대 6
    pca = PCA(k).fit(z[tr])
    rng = np.random.default_rng(0)
    tri = np.where(tr)[0]
    iso = IsolationForest(n_estimators=100, random_state=0).fit(z[rng.choice(tri, min(200_000, len(tri)), replace=False)])
    dv = ANALOG.index("DV_pressure")
    dv0 = float(z[tr, dv].min())
    methods = {
        "rule_DV_pressure": lambda a: a[:, dv] - dv0,   # 0 이상이 되게 train 최솟값만큼 이동 (임계값 식이 양수 점수 전제)
        f"PCA(k={k})": lambda a: ((a - pca.inverse_transform(pca.transform(a))) ** 2).mean(1),
        "IsolationForest": lambda a: -iso.score_samples(a),
    }

    date = df["timestamp"].dt.strftime("%Y-%m-%d").to_numpy()
    fault_row = np.zeros(len(df), bool)
    for a, b in FAULTS:
        fault_row |= ((df["timestamp"] >= a) & (df["timestamp"] <= b)).to_numpy()
    days = [d for d in pd.unique(date) if d >= "2020-04-01"]
    rows, table = [], []
    for name, fn in methods.items():
        sm, fz = np.full(len(df), np.nan), np.zeros(len(df), bool)
        for d in days:
            i = np.where(date == d)[0]
            sm[i], fz[i] = day_scores(t[i], z[i], fn)
        val = (date >= "2020-04-01") & (date < "2020-04-11") & ~np.isnan(sm) & ~fz
        f1 = (date == "2020-04-18") & ~np.isnan(sm) & ~fz
        thr = float(np.sqrt(np.quantile(sm[val], 0.999) * np.median(sm[f1])))
        for d in days:
            if d < "2020-04-11":
                continue
            i = np.where(date == d)[0]
            judged = ~np.isnan(sm[i])
            jh, fh = judged.sum() * STEP_H, (judged & fz[i]).sum() * STEP_H
            if judged.sum() == 0 or fh >= jh / 2:
                lv, ah = "UNANALYZED", np.nan
            else:
                ah = (judged & ~fz[i] & (sm[i] > thr)).sum() * STEP_H
                lv = level(ah)
            kind = "failure" if d in FAIL_DAYS else ("boundary" if d in BOUNDARY else "normal")
            rows.append({"method": name, "date": d, "kind": kind, "level": lv, "alarm_hours": round(ah, 2)})
        fin = (date >= "2020-05-25") & ~np.isnan(sm) & ~fz
        al = sm > thr
        tp, fp = (fin & al & fault_row).sum(), (fin & al & ~fault_row).sum()
        table.append({"method": name, "threshold": round(thr, 4),
                      "row_FPR": f"{fp / max((fin & ~fault_row).sum(), 1):.2%}",
                      "precision": round(tp / max(tp + fp, 1), 3),
                      "recall": round(tp / max((fin & fault_row).sum(), 1), 3)})

    daily = pd.DataFrame(rows)
    if lstm_daily:
        l = pd.read_csv(lstm_daily)
        l["method"] = "LSTM-AE(번들)"
        daily = pd.concat([daily, l[["method", "date", "kind", "level", "alarm_hours"]]])
        table.append({"method": "LSTM-AE(번들)", "threshold": 0.8985, "row_FPR": "0.38%(윈도우)",
                      "precision": 0.885, "recall": 0.923})
    daily.to_csv("baseline_daily.csv", index=False)

    out = []
    for m, g in daily.groupby("method", sort=False):
        f = g[g["date"] >= "2020-05-25"]
        nf, nn = f[f["kind"] == "failure"], f[(f["kind"] == "normal") & (f["level"] != "UNANALYZED")]
        t1 = g[g["date"] == "2020-04-18"]["level"]
        out.append({"method": m,
                    "고장일 탐지(최종)": f"{(nf['level'].isin(['WARNING', 'DANGER'])).sum()}/{len(nf)}",
                    "고장일 DANGER": int((nf["level"] == "DANGER").sum()),
                    "정상일 경보(최종)": f"{(nn['level'] != 'NORMAL').sum()}/{len(nn)}",
                    "정상일 DANGER": int((nn["level"] == "DANGER").sum()),
                    "고장1(조정)": t1.iloc[0] if len(t1) else "-"})
    print("\n[하루 단위]\n" + pd.DataFrame(out).to_string(index=False))
    print("\n[행 단위, 최종 평가 05-25~]\n" + pd.DataFrame(table).to_string(index=False))
    f = daily[(daily["kind"] == "failure")].pivot(index="date", columns="method", values="level")
    print("\n[고장일별 등급]\n" + f.to_string())
    print("\n저장: baseline_daily.csv")


if __name__ == "__main__":
    main(*sys.argv[1:3])
