import copy, json, os, platform, sys, tarfile, time
sys.modules["transformers"] = None   # 서버의 transformers가 torch 2.1.2와 충돌해서 차단
import numpy as np
import torch
import torch.nn as nn

CFG = {
    "hidden": 64, "num_layers": 1,
    "batch_size": 256, "lr": 1e-3,
    "max_epochs": 50, "patience": 5,
    "threshold_quantile": 0.999,     # val 복원 오차의 상위 0.1% 지점을 기준값으로
    "seed": 0,
}
D = "processed"

# ---------- 데이터 ----------
assert torch.cuda.is_available(), "GPU가 안 잡힘"
dev = torch.device("cuda")
meta = json.load(open(D + "/meta.json"))
L = meta["window_length"]
X = torch.from_numpy(np.load(D + "/X.npy")).to(dev)
st = {k: torch.from_numpy(np.load(D + "/starts_%s.npy" % k)).to(dev) for k in ["train", "val", "test"]}
offs = torch.arange(L, device=dev)

def batch(starts):
    return X[starts[:, None] + offs]            # (B, L, 15)

# ---------- 모델 ----------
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

torch.manual_seed(CFG["seed"])
model = LSTMAE(X.shape[1], CFG["hidden"], CFG["num_layers"]).to(dev)
opt = torch.optim.Adam(model.parameters(), lr=CFG["lr"])

@torch.no_grad()
def window_scores(starts, bs=4096):             # 윈도우별 복원 오차(MSE) = 이상 점수
    model.eval()
    out = []
    for i in range(0, len(starts), bs):
        x = batch(starts[i:i + bs])
        out.append(((model(x) - x) ** 2).mean(dim=(1, 2)))
    return torch.cat(out).cpu().numpy()

# ---------- 학습 (val loss 기준 early stopping) ----------
best_val, best_state, bad, t0 = float("inf"), None, 0, time.time()
for epoch in range(1, CFG["max_epochs"] + 1):
    model.train()
    perm = st["train"][torch.randperm(len(st["train"]), device=dev)]
    total, n = 0.0, 0
    for i in range(0, len(perm), CFG["batch_size"]):
        x = batch(perm[i:i + CFG["batch_size"]])
        loss = ((model(x) - x) ** 2).mean()
        opt.zero_grad()
        loss.backward()
        opt.step()
        total += loss.item() * len(x)
        n += len(x)
    val = float(window_scores(st["val"]).mean())
    mark = ""
    if val < best_val - 1e-5:
        best_val, bad, mark = val, 0, " *"
        best_state = copy.deepcopy({k: v.cpu() for k, v in model.state_dict().items()})
    else:
        bad += 1
    print("epoch %2d | train %.4f | val %.4f%s" % (epoch, total / n, val, mark))
    if bad >= CFG["patience"]:
        print("early stopping")
        break
model.load_state_dict(best_state)
train_sec = time.time() - t0
print("학습 %.1f초 | best val %.4f" % (train_sec, best_val))

# ---------- threshold: 정상 val 점수의 분위수 ----------
s_val = window_scores(st["val"])
thr = float(np.quantile(s_val, CFG["threshold_quantile"]))
print("threshold %.4f (val 점수 중앙값 %.4f, 최대 %.4f)" % (thr, np.median(s_val), s_val.max()))

# ---------- test 평가 ----------
ts = np.load(D + "/timestamp.npy")
st_te = st["test"].cpu().numpy()
y = np.load(D + "/y_test.npy").astype(bool)
s_te = window_scores(st["test"])
pred = s_te > thr
t_end = ts[st_te + L - 1]                       # 각 윈도우의 마지막 시각

tp, fp, fn = int((pred & y).sum()), int((pred & ~y).sum()), int((~pred & y).sum())
prec = tp / max(tp + fp, 1)
rec = tp / max(tp + fn, 1)
f1 = 2 * prec * rec / max(prec + rec, 1e-9)
far = float(pred[~y].mean())
print("\n[윈도우 단위] precision %.3f | recall %.3f | F1 %.3f | 정상 구간 오경보율 %.2f%%"
      % (prec, rec, f1, far * 100))

events = []
print("[고장 단위]")
for s, e in meta["failures"]:
    s64, e64 = np.datetime64(s), np.datetime64(e)
    in_ev = (t_end >= s64) & (t_end <= e64)
    pre = (t_end >= s64 - np.timedelta64(24, "h")) & (t_end < s64)
    hit = float(pred[in_ev].mean()) if in_ev.any() else 0.0
    pre_rate = float(pred[pre].mean()) if pre.any() else 0.0
    events.append({"start": s, "end": e, "detected": bool(hit > 0),
                   "in_event_alarm_rate": hit, "pre_24h_alarm_rate": pre_rate})
    print("  %s ~ %s | 탐지 %s | 구간 내 경보율 %5.1f%% | 직전 24시간 경보율 %5.1f%%"
          % (s, e, "O" if hit > 0 else "X", hit * 100, pre_rate * 100))
print("  => 고장 %d건 중 %d건 탐지" % (len(events), sum(ev["detected"] for ev in events)))

# ---------- 번들 저장 ----------
version = "lstm-ae-" + time.strftime("%Y%m%d-%H%M%S")
out = os.path.join("bundles", version)
os.makedirs(out)

torch.save(best_state, os.path.join(out, "model.pt"))

def dump(name, obj):
    with open(os.path.join(out, name), "w") as f:
        json.dump(obj, f, indent=2, ensure_ascii=False)

dump("config.json", {
    "bundle_version": version,
    "model": {"type": "LSTM-AE", "n_features": int(X.shape[1]),
              "hidden": CFG["hidden"], "num_layers": CFG["num_layers"]},
    "window_length": L, "sampling_interval_sec": 10, "gap_sec": meta["gap_sec"],
    "features": meta["features"],
    "score": "window reconstruction MSE (mean over time and features)",
    "training": CFG,
    "data": {"dataset": "MetroPT-3", "train_end": meta["train_end"], "val_end": meta["val_end"]},
    "versions": {"python": platform.python_version(), "torch": torch.__version__, "numpy": np.__version__},
})
dump("normalization.json", {
    "method": "z-score, statistics from train split only",
    "analog": meta["analog"], "digital_passthrough": meta["digital"],
    "mean": meta["mean"], "std": meta["std"],
})
dump("threshold.json", {
    "value": thr, "method": "quantile of validation window scores",
    "quantile": CFG["threshold_quantile"],
    "val_score_median": float(np.median(s_val)), "val_score_max": float(s_val.max()),
})
dump("metrics.json", {
    "best_val_loss": best_val, "train_seconds": train_sec,
    "window_level": {"precision": prec, "recall": rec, "f1": f1, "false_alarm_rate_normal": far},
    "event_level": events,
})

tar_path = out + ".tar.gz"
with tarfile.open(tar_path, "w:gz") as tar:
    tar.add(out, arcname=version)

print("\n번들 저장 완료:", out)
for fn in sorted(os.listdir(out)):
    print("  %-20s %8.1f KB" % (fn, os.path.getsize(os.path.join(out, fn)) / 1e3))
print("S3 업로드용:", tar_path, "(%.1f KB)" % (os.path.getsize(tar_path) / 1e3))