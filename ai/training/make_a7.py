"""processed/ (센서 15개) → processed_a7/ (아날로그 7개만). 학과 GPU 서버에서 실행.

정규화된 X.npy에서 디지털 열만 잘라낸다. 아날로그 정규화 통계(mean, std)와 분할(starts_*)은 그대로다.
실행: python make_a7.py   (processed/ 와 같은 폴더에서)
"""
import json
import os
import shutil

import numpy as np

SRC, DST = "processed", "processed_a7"

os.makedirs(DST, exist_ok=True)
meta = json.load(open(SRC + "/meta.json"))
idx = [meta["features"].index(a) for a in meta["analog"]]

X = np.load(SRC + "/X.npy")
np.save(DST + "/X.npy", X[:, idx])
for f in os.listdir(SRC):
    if f not in ("X.npy", "meta.json"):
        shutil.copy(os.path.join(SRC, f), DST)

meta["features"] = list(meta["analog"])
meta["digital"] = []
with open(DST + "/meta.json", "w") as fp:
    json.dump(meta, fp, indent=2, ensure_ascii=False)

print("X", X.shape, "->", np.load(DST + "/X.npy").shape)
print("features", meta["features"])
