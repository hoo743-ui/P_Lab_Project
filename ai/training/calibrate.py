import glob, json, sys
sys.modules["transformers"] = None
import numpy as np
import pandas as pd
import torch
import torch.nn as nn

K_MIN = 60                                             # 평활 구간(분)
B = sorted(glob.glob("bundles/lstm-ae-*/"))[-1]
cfg = json.load(open(B + "config.json"))
D = "processed"
meta = json.load(open(D + "/meta.json"))
L = cfg["window_length"]
dev = torch.device("cuda")
X = torch.from_numpy(np.load(D + "/X.npy")).to(dev)
ts = np.load(D + "/timestamp.npy")
offs = torch.arange(L, device=dev)

class LSTMAE(nn.Module):
    def __init__(self, n_feat, hidden, num_layers):
        super().__init__()
        self.enc = nn.LSTM(n_feat, hidden, num_layers, batch_first=True)
        self.dec = nn.LSTM(hidden, hidden, num_layers, batch_first=True)
        self.out = nn.Linear(hidden, n_feat)

    def forward(self, x):
        _, (h, _) = self.enc(x)
        z = h[-1].unsqueeze(1).repeat(1, x.size(1), 1)
        y, _ = self.dec(z)
        return self.out(y)

m = cfg["model"]
model = LSTMAE(m["n_features"], m["hidden"], m["num_layers"]).to(dev)
model.load_state_dict(torch.load(B + "model.pt", map_location=dev))
model.eval()

def scores(starts_np):
    st = torch.from_numpy(starts_np).to(dev)
    out = []
    with torch.no_grad():
        for i in range(0, len(st), 4096):
            x = X[st[i:i + 4096][:, None] + offs]
            out.append(((model(x) - x) ** 2).mean(dim=(1, 2)).cpu())
    return torch.cat(out).numpy()

def smooth(score, t_end, stride):                      # 연속 구간 안에서만 1시간 중앙값
    k = max(K_MIN * 6 // stride, 1)                    # 1분 = 6포인트
    dt = np.diff(t_end).astype("timedelta64[s]").astype(np.int64)
    seg = np.concatenate([[0], np.cumsum(dt > 120)])
    s = pd.Series(score)
    return s.groupby(seg).transform(lambda v: v.rolling(k, min_periods=k // 2).median()).to_numpy()

st_va = np.load(D + "/starts_val.npy")
sv = smooth(scores(st_va), ts[st_va + L - 1], 5)
st_te = np.load(D + "/starts_test.npy")
t_te = ts[st_te + L - 1]
ste = smooth(scores(st_te), t_te, 1)
y = np.load(D + "/y_test.npy").astype(bool)
valid = ~np.isnan(ste)                                 # 구간 시작 30분은 판정 보류

q = np.nanquantile(sv, [0.5, 0.99, 0.999, 1.0])
print("val 평활 점수: 중앙값 %.4f | 99%% %.4f | 99.9%% %.4f | 최대 %.4f" % tuple(q))
thr_rule = float(q[2])

evs = [(np.datetime64(s), (t_te >= np.datetime64(s)) & (t_te <= np.datetime64(e))) for s, e in meta["failures"]]

print("\n threshold | 오경보율 | precision | recall | 고장1  고장2  고장3  고장4 (구간 내 경보율 %) | 첫 경보까지(분)")
for tag, thr in [("val규칙", thr_rule)] + [("참고", t) for t in [0.05, 0.1, 0.2, 0.3, 0.5, 0.8, 1.0]]:
    pred = ste > thr                                   # NaN은 False
    tp = int((pred & y).sum()); fp = int((pred & ~y).sum()); fn = int((~pred & y & valid).sum())
    far = pred[~y & valid].mean() * 100
    rates, delays = [], []
    for s64, mask in evs:
        mv = mask & valid
        rates.append(pred[mv].mean() * 100 if mv.any() else float("nan"))
        hit = np.where(mask & pred)[0]
        delays.append("%d" % ((t_te[hit[0]] - s64) / np.timedelta64(1, "m")) if len(hit) else "-")
    print(" %s %.4f | %6.2f%% |   %.3f   | %.3f  | %5.1f %5.1f %5.1f %5.1f | %s"
          % (tag.ljust(5), thr, far, tp / max(tp + fp, 1), tp / max(tp + fn, 1),
             rates[0], rates[1], rates[2], rates[3], " / ".join(delays)))


print("\n[월별 정상 구간 오경보율 %]")
month = pd.DatetimeIndex(t_te).month.to_numpy()
for thr in [thr_rule, 0.3, 1.0]:
    pred = ste > thr
    cells = []
    for mo in range(4, 9):
        mk = (month == mo) & ~y & valid
        cells.append("%d월 %5.1f" % (mo, pred[mk].mean() * 100))
    print("  thr %.2f | %s" % (thr, " | ".join(cells)))

print("\n[thr 1.0 기준, 라벨 밖에서 30분 이상 이어진 경보 묶음]")
idx = np.where((ste > 1.0) & ~y)[0]
tt = t_te[idx]
brk = np.where(np.diff(tt) > np.timedelta64(30, "m"))[0]
firsts = np.concatenate([[0], brk + 1])
lasts = np.concatenate([brk, [len(idx) - 1]])
fs = [np.datetime64(s) for s, e in meta["failures"]]
fe = [np.datetime64(e) for s, e in meta["failures"]]
H = np.timedelta64(1, "h")
for a, b in zip(firsts, lasts):
    dur = (tt[b] - tt[a]) / H
    if dur < 0.5:
        continue
    rel = []
    for k in range(len(fs)):
        if tt[b] <= fs[k] and (fs[k] - tt[b]) / H <= 72:
            rel.append("고장%d 시작 %.1f시간 전까지" % (k + 1, (fs[k] - tt[b]) / H))
        if tt[a] >= fe[k] and (tt[a] - fe[k]) / H <= 72:
            rel.append("고장%d 종료 %.1f시간 후부터" % (k + 1, (tt[a] - fe[k]) / H))
    print("  %s ~ %s | %5.1f시간 | %s" % (tt[a], tt[b], dur, ", ".join(rel) or "고장과 무관"))

print("\n[라벨 밖 긴 경보 구간의 센서 모습] train 기준 z값 평균 (COMP는 가동 비율)")
Xc = X.cpu().numpy()
lab = np.load(D + "/label.npy").astype(bool)
cols = ["DV_pressure", "Oil_temperature", "TP3", "Motor_current", "COMP"]
ci = [cfg["features"].index(c) for c in cols]

def show(name, mask):
    print("  %-14s " % name + " | ".join("%s %6.2f" % (c, Xc[mask, j].mean()) for c, j in zip(cols, ci)))

def between(a, b):
    return (ts >= np.datetime64(a)) & (ts <= np.datetime64(b))

show("normal 4/1-10", between("2020-04-01", "2020-04-10T23:59:59"))
show("failures(all)", lab)
show("04-12 episode", between("2020-04-12T12:21", "2020-04-13T00:11"))
show("05-13 episode", between("2020-05-13T14:14", "2020-05-14T00:56"))
show("05-19 episode", between("2020-05-19T22:54", "2020-05-20T19:48"))

CUT = np.datetime64("2020-05-25")
tune = t_te < CUT
f1_med = float(np.nanmedian(ste[tune & y]))
thr_new = float(np.sqrt(thr_rule * f1_med))
print("\n[새 규칙] thr = sqrt(val 99.9%% %.4f x 고장1 중앙값 %.4f) = %.4f" % (thr_rule, f1_med, thr_new))

fin = ~tune & valid
pred = ste > thr_new
tp = int((pred & y & fin).sum()); fp = int((pred & ~y & fin).sum()); fn = int((~pred & y & fin).sum())
print("[최종 평가 5/25~9/1] 오경보율 %.2f%% | precision %.3f | recall %.3f"
      % (pred[~y & fin].mean() * 100, tp / max(tp + fp, 1), tp / max(tp + fn, 1)))
for k, (s64, mask) in enumerate(evs[1:], 2):
    hit = np.where(mask & pred)[0]
    delay = "%d분" % ((t_te[hit[0]] - s64) / np.timedelta64(1, "m")) if len(hit) else "미탐지"
    print("  고장%d | 구간 내 경보율 %5.1f%% | 첫 경보까지 %s" % (k, pred[mask & valid].mean() * 100, delay))
for mo in [6, 7, 8]:
    mk = (month == mo) & ~y & fin
    print("  %d월 정상 구간 오경보율 %.1f%%" % (mo, pred[mk].mean() * 100))


# ---------- 번들 확정: threshold / config / metrics 갱신 후 재압축 ----------
import os, tarfile

bdir = B.rstrip("/")
ev_final = []
for k, (s64, mask) in enumerate(evs[1:], 2):
    hit = np.where(mask & pred)[0]
    ev_final.append({
        "failure": k, "start": meta["failures"][k - 1][0], "end": meta["failures"][k - 1][1],
        "detected": bool(len(hit) > 0),
        "in_event_alarm_rate": float(pred[mask & valid].mean()),
        "minutes_to_first_alarm": float((t_te[hit[0]] - s64) / np.timedelta64(1, "m")) if len(hit) else None,
    })

def dump(name, obj):
    with open(os.path.join(bdir, name), "w") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)

dump("threshold.json", {
    "value": thr_new,
    "applies_to": "rolling median of window scores",
    "smoothing": {"method": "rolling_median", "window_minutes": K_MIN,
                  "min_periods_minutes": K_MIN // 2, "segment_gap_sec": 120},
    "rule": "sqrt(val 99.9% quantile x median smoothed score of failure 1 in tuning period)",
    "val_q999": thr_rule, "tuning_failure_median": f1_med,
    "tuning_period": ["2020-04-11", "2020-05-24"],
})
cfg["decision"] = {"score_smoothing_minutes": K_MIN, "min_history_points": K_MIN * 6 // 2 + L,
                   "recommended_history_points": K_MIN * 6 + L}
dump("config.json", cfg)
dump("metrics.json", {
    "final_test_period": ["2020-05-25", "2020-09-01"],
    "false_alarm_rate_normal": float(pred[~y & fin].mean()),
    "precision": tp / max(tp + fp, 1), "recall": tp / max(tp + fn, 1),
    "event_level": ev_final,
    "monthly_false_alarm_rate": {str(mo): float(pred[(month == mo) & ~y & fin].mean()) for mo in [6, 7, 8]},
    "note": "label 밖 지속 이상 구간(4/12, 5/13, 5/19)은 고장과 동일 센서 패턴. 공식 라벨 기준 오경보로 집계됨.",
})

tar_path = bdir + ".tar.gz"
with tarfile.open(tar_path, "w:gz") as tar:
    tar.add(bdir, arcname=os.path.basename(bdir))
print("\n번들 확정:", bdir)
print(open(os.path.join(bdir, "threshold.json")).read())
print("S3 업로드용:", tar_path, "(%.1f KB)" % (os.path.getsize(tar_path) / 1e3))