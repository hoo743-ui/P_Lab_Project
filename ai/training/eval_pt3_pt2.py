"""서비스 번들(7개 센서)로 MetroPT-3와 MetroPT-2를 하루씩 판정하고, 등급 기준(강도 vs 시간)을 다시 비교한다.
판정 규칙은 레포 ai/app/pipeline.py와 같다. MetroPT-2는 학습·조정에 쓰지 않고 MetroPT-3 설정 그대로 한 번만 적용한다.

실행 (학과 서버 ~/p-project):
  CUDA_VISIBLE_DEVICES=1 python -u eval_pt3_pt2.py processed_a7 MetroPT2_10s.csv bundles/lstm-ae-20261207-043739
"""
import json
import os
import sys

sys.modules["transformers"] = None
import numpy as np
import pandas as pd
import torch
from torch import nn

FAIL3 = {"2020-04-18", "2020-05-30", "2020-06-05", "2020-06-06", "2020-06-07", "2020-07-15"}
BOUNDARY3 = {"2020-05-29"}
SUSPECT3 = {"2020-04-12", "2020-05-13", "2020-05-19", "2020-05-20"}
FAIL2 = {"2022-06-04": "air_leak", "2022-07-11": "oil_leak", "2022-07-12": "oil_leak",
         "2022-07-13": "oil_leak", "2022-07-14": "oil_leak"}
SMOOTH, SMOOTH_MIN, EPS, TOP = 360, 180, 1e-6, 180


class LSTMAE(nn.Module):
    def __init__(self, n_features, hidden=64, num_layers=1, window=60):
        super().__init__()
        self.window = window
        self.enc = nn.LSTM(n_features, hidden, num_layers, batch_first=True)
        self.dec = nn.LSTM(hidden, hidden, num_layers, batch_first=True)
        self.out = nn.Linear(hidden, n_features)

    def forward(self, x):
        _, (h, _) = self.enc(x)
        z = h[-1].unsqueeze(1).repeat(1, self.window, 1)
        y, _ = self.dec(z)
        return self.out(y)


def jload(p):
    with open(p, encoding="utf-8") as fp:
        return json.load(fp)


def level(h):
    return "DANGER" if h >= 3 else ("WARNING" if h >= 0.5 else "NORMAL")


def auc(pos, neg):
    """고장일 하나와 그 외 날 하나를 골랐을 때 고장일 값이 더 큰 비율 (같으면 0.5)."""
    if not len(pos) or not len(neg):
        return float("nan")
    p, n = np.asarray(pos)[:, None], np.asarray(neg)[None, :]
    return float(((p > n) + 0.5 * (p == n)).mean())


def main(pt3_dir, pt2_csv, bundle_dir):
    cfg = jload(os.path.join(bundle_dir, "config.json"))
    norm = jload(os.path.join(bundle_dir, "normalization.json"))
    thj = jload(os.path.join(bundle_dir, "threshold.json"))
    thr = float(thj["value"])
    feats = list(cfg["features"])
    w = int(cfg["window_length"])
    gap = float(cfg.get("gap_sec", 60))
    step_h = float(cfg.get("sampling_interval_sec", 10)) / 3600
    analog = list(norm["analog"])
    pick = lambda v: np.asarray([v[a] for a in analog] if isinstance(v, dict) else v, dtype=np.float64)
    mean, std = pick(norm["mean"]), pick(norm["std"])
    std[std == 0] = 1.0
    ai = [feats.index(a) for a in analog]
    print("번들", os.path.basename(bundle_dir.rstrip("/")), "| 임계값", thr, "| 센서", feats)
    print("threshold.json:", {k: v for k, v in thj.items() if not isinstance(v, (list, dict))}, flush=True)

    dev = "cuda" if torch.cuda.is_available() else "cpu"
    mc = cfg.get("model", {}) or {}
    model = LSTMAE(len(feats), int(mc.get("hidden", 64)), int(mc.get("num_layers", 1)), w)
    model.load_state_dict(torch.load(os.path.join(bundle_dir, "model.pt"), map_location="cpu"))
    model.to(dev).eval()

    def scores(win):
        out = []
        with torch.no_grad():
            for i in range(0, len(win), 2048):
                x = torch.from_numpy(win[i:i + 2048].astype(np.float32)).to(dev)
                out.append(((model(x) - x) ** 2).mean(dim=(1, 2)).cpu().numpy())
        return np.concatenate(out)

    def run_days(ts, X, kind_of, start):
        t = ts.to_numpy("datetime64[s]")
        date = ts.strftime("%Y-%m-%d").to_numpy()
        rows = []
        for d in sorted(set(date)):
            if d < start:
                continue
            idx = np.where(date == d)[0]
            dt, dx = t[idx], X[idx]
            cuts = np.where(np.diff(dt).astype(np.int64) > gap)[0] + 1
            judged = frozen = alarm = 0
            usable_sm = []
            for seg in np.split(np.arange(len(idx)), cuts):
                if len(seg) < w:
                    continue
                sx = dx[seg[0]:seg[-1] + 1]
                win = np.lib.stride_tricks.sliding_window_view(sx, w, axis=0).transpose(0, 2, 1)
                sm = pd.Series(scores(np.ascontiguousarray(win))).rolling(SMOOTH, min_periods=SMOOTH_MIN).median().to_numpy()
                ch = (np.abs(np.diff(sx[:, ai], axis=0)) > EPS).any(axis=1)
                cc = np.concatenate([[0], np.cumsum(ch)])
                st = np.arange(len(sm))
                fz = (cc[st + w - 1] - cc[st]) == 0
                j = ~np.isnan(sm)
                judged += j.sum()
                frozen += (j & fz).sum()
                alarm += (j & ~fz & (sm > thr)).sum()
                usable_sm.append(sm[j & ~fz])
            us = np.concatenate(usable_sm) if usable_sm else np.array([])
            jh, fh, ah = judged * step_h, frozen * step_h, alarm * step_h
            status = "insufficient_data" if judged == 0 else ("sensor_frozen" if fh >= jh / 2 else "ok")
            k = min(TOP, len(us))
            inten = float(np.partition(us, -k)[-k]) if k else float("nan")       # 상위 30분 지점 (강도)
            peak = float(us.max()) if len(us) else float("nan")
            rows.append({"date": d, "kind": kind_of(d), "status": status, "judged_hours": round(jh, 2),
                         "alarm_hours": round(ah, 2), "intensity": round(inten, 4), "peak": round(peak, 4),
                         "level": level(ah) if status == "ok" else "UNANALYZED"})
        return pd.DataFrame(rows)

    # MetroPT-3 (processed_a7: train 통계로 이미 정규화됨)
    meta = jload(os.path.join(pt3_dir, "meta.json"))
    cols = next((meta[k] for k in ("features", "columns", "sensors", "analog") if k in meta), None) or feats
    assert list(cols) == feats, f"열 순서가 번들과 다름: {list(cols)} vs {feats}"
    X3 = np.load(os.path.join(pt3_dir, "X.npy")).astype(np.float64)
    ts3 = np.load(os.path.join(pt3_dir, "timestamp.npy"), allow_pickle=True)
    ts3 = pd.to_datetime(ts3, unit=("ns" if ts3.max() > 1e17 else "s")) if ts3.dtype.kind in "iu" else pd.to_datetime(ts3)
    tr = (ts3 >= "2020-02-01") & (ts3 < "2020-04-01")
    if not (np.all(np.abs(X3[tr][:, ai].mean(0)) < 0.05) and np.all(np.abs(X3[tr][:, ai].std(0) - 1) < 0.05)):
        X3[:, ai] = (X3[:, ai] - mean) / std
    k3 = lambda d: "failure" if d in FAIL3 else ("boundary" if d in BOUNDARY3 else ("suspect" if d in SUSPECT3 else "normal"))
    d3 = run_days(ts3, X3, k3, "2020-04-11")
    d3.to_csv("daily_lstm7_pt3.csv", index=False)
    print("MetroPT-3 완료", len(d3), "일", flush=True)

    # MetroPT-2 (원본 10초 CSV: MetroPT-3 train 통계로 정규화, 학습·조정 없음)
    df2 = pd.read_csv(pt2_csv)
    df2.columns = [str(c).strip() for c in df2.columns]
    tcol = "timestamp" if "timestamp" in df2.columns else df2.columns[0]
    df2[tcol] = pd.to_datetime(df2[tcol])
    df2 = df2.sort_values(tcol).reset_index(drop=True)
    X2 = df2[feats].to_numpy(np.float64)
    X2[:, ai] = (X2[:, ai] - mean) / std
    ts2 = pd.DatetimeIndex(df2[tcol])
    print("MetroPT-2", X2.shape, ts2.min(), "~", ts2.max(), flush=True)
    d2 = run_days(ts2, X2, lambda d: "failure" if d in FAIL2 else "normal", "0000")
    d2.to_csv("daily_lstm7_pt2.csv", index=False)

    ok = lambda d: d[(d["status"] == "ok") & (d["judged_hours"] >= 0.5)]
    print("\n===== MetroPT-3 (서비스 번들) =====")
    fin = ok(d3[d3["date"] >= "2020-05-25"])
    for k in ["normal", "failure"]:
        s = fin[fin["kind"] == k]
        print(f"  최종 {k} {len(s)}일 → {s['level'].value_counts().to_dict()} | 경보 최대 {s['alarm_hours'].max():.2f}h")

    print("\n===== MetroPT-2 (외부 검증, 설정 그대로) =====")
    o2 = ok(d2)
    for k in ["normal", "failure"]:
        s = o2[o2["kind"] == k]
        print(f"  {k} {len(s)}일 → {s['level'].value_counts().to_dict()} | 경보 최대 {s['alarm_hours'].max():.2f}h")
    print(d2[d2["kind"] == "failure"][["date", "status", "alarm_hours", "intensity", "level"]].to_string(index=False))
    print("  미분석:", int((d2["level"] == "UNANALYZED").sum()), "일")

    print("\n===== 등급 기준 비교 (강도 vs 시간), 서비스 번들 =====")
    both = pd.concat([ok(d3[~d3["kind"].isin(["boundary", "suspect"])]).assign(ds="pt3"), o2.assign(ds="pt2")])   # 경계일·의심일 제외
    sub = both[both["alarm_hours"] >= 0.5]
    f, n = sub[sub["kind"] == "failure"], sub[sub["kind"] != "failure"]
    print(f"  경보 30분 이상인 날: {len(sub)}일 (고장일 {len(f)}, 그 외 {len(n)})")
    print(f"  분리도 시간 {auc(f['alarm_hours'], n['alarm_hours']):.3f} | 강도 {auc(f['intensity'], n['intensity']):.3f} | 최고점 {auc(f['peak'], n['peak']):.3f}")
    print(f"  고장일 최고점 {f['peak'].min():.2f}~{f['peak'].max():.2f} | 그 외 최고점 {n['peak'].min():.2f}~{n['peak'].max():.2f}")
    print(f"  고장일 경보 {f['alarm_hours'].min():.2f}~{f['alarm_hours'].max():.2f}h | 그 외 경보 {n['alarm_hours'].min():.2f}~{n['alarm_hours'].max():.2f}h")
    print("\n저장: daily_lstm7_pt3.csv, daily_lstm7_pt2.csv")


if __name__ == "__main__":
    main(*sys.argv[1:4])
