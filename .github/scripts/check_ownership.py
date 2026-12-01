"""PR이 담당 영역 밖의 파일을 고쳤는지 검사한다.

- 자기 영역 파일, 누구나 고칠 수 있는 영역("*") → 통과
- 남의 영역 파일 → 그 영역 담당자 중 한 명이 PR을 승인(Approve)해야 통과
- 공용 영역("shared": true) → 본인이 담당자여도 다른 담당자 한 명의 승인 필요
- 담당자가 아직 비어 있는 영역 → maintainers 승인 필요
- maintainers가 올린 PR → 전부 통과
- owners.json에 없는 사람 → 실패 (아이디 등록 필요)

환경변수: PR_AUTHOR, BASE_REF, PR_NUMBER, GITHUB_REPOSITORY, GITHUB_TOKEN
"""
import json
import os
import subprocess
import sys
import urllib.request

CONFIG = ".github/owners.json"


def changed_files(base_ref):
    out = subprocess.run(["git", "diff", "--name-only", "origin/{}...HEAD".format(base_ref)],
                         check=True, capture_output=True, text=True).stdout
    return [f for f in out.splitlines() if f.strip()]


def area_of(path, areas):
    best, best_len = None, -1
    for name, area in areas.items():
        for p in area["paths"]:
            hit = path == p or (p.endswith("/") and path.startswith(p))
            if hit and len(p) > best_len:
                best, best_len = name, len(p)
    return best


def approvers(repo, number, token):
    if not (repo and number and token):
        return set()
    url = "https://api.github.com/repos/{}/pulls/{}/reviews?per_page=100".format(repo, number)
    req = urllib.request.Request(url, headers={"Authorization": "Bearer " + token,
                                               "Accept": "application/vnd.github+json"})
    with urllib.request.urlopen(req) as res:
        reviews = json.load(res)
    latest = {}
    for r in reviews:  # 사람마다 마지막 리뷰 상태만 본다
        if r.get("state") in ("APPROVED", "CHANGES_REQUESTED", "DISMISSED"):
            latest[r["user"]["login"].lower()] = r["state"]
    return {u for u, s in latest.items() if s == "APPROVED"}


def summary(lines):
    path = os.environ.get("GITHUB_STEP_SUMMARY")
    text = "\n".join(lines) + "\n"
    print(text)
    if path:
        with open(path, "a", encoding="utf-8") as f:
            f.write(text)


def main():
    cfg = json.load(open(CONFIG, encoding="utf-8"))
    areas = cfg["areas"]
    maintainers = {m.lower() for m in cfg.get("maintainers", [])}
    author = os.environ["PR_AUTHOR"].lower()
    files = changed_files(os.environ.get("BASE_REF", "develop"))

    if author in maintainers:
        summary(["### 담당 영역 검사: 통과", "", "maintainer(`{}`)의 PR이라 검사를 건너뜁니다.".format(author)])
        return 0

    known = {o.lower() for a in areas.values() for o in a["owners"] if o != "*"}
    if author not in known:
        summary(["### 담당 영역 검사: 실패", "",
                 "`{}`가 `.github/owners.json`에 없습니다. 담당 영역 등록을 요청하세요.".format(author)])
        return 1

    approved = approvers(os.environ.get("GITHUB_REPOSITORY"), os.environ.get("PR_NUMBER"),
                         os.environ.get("GITHUB_TOKEN")) - {author}

    rows, failed = [], False
    for f in files:
        name = area_of(f, areas)
        area = areas[name] if name else {}
        owners = [o.lower() for o in area.get("owners", [])]
        shared = area.get("shared", False)
        if "*" in owners or (author in owners and not shared):
            continue  # 자기 영역
        need = (set(owners) - {author}) or set(maintainers)
        ok = bool(need & approved)
        failed |= not ok
        who = ", ".join("@" + n for n in sorted(need))
        rows.append("| `{}` | {} | {} | {} |".format(f, name or "(미지정)", who, "승인됨" if ok else "**승인 필요**"))

    if not rows:
        summary(["### 담당 영역 검사: 통과", "", "모든 파일이 `{}`의 담당 영역 안에 있습니다.".format(author)])
        return 0

    head = "실패" if failed else "통과 (담당자 승인 완료)"
    summary(["### 담당 영역 검사: " + head, "",
             "담당 영역 밖의 파일이 있습니다. 해당 담당자 중 한 명이 이 PR을 **Approve**하면 통과합니다.", "",
             "| 파일 | 영역 | 승인할 사람 | 상태 |", "|---|---|---|---|"] + rows)
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main())