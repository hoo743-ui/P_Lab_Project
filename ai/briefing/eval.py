"""검증 파이프라인: 스킬·모델을 바꿀 때마다 같은 입력 세트로 돌려 합격 여부를 판정한다.
실행 (학과 GPU 서버):
  CUDA_VISIBLE_DEVICES=1 python eval.py --model Qwen/Qwen2.5-7B-Instruct [--real 1호기=pred_1.json 2호기=pred_2.json 3호기=pred_3.json]
  모델 없이 흐름만: python eval.py --dry
  파인튜닝 비교: --adapter adapters/<이름> --short   (스킬 전문 대신 짧은 지시문)
  사례 섞기: --shuffle-cases   (과거 사례를 설비 이름과 상관없이 무작위로 붙임 = DB 사람 판정 흉내)
  무작위 대량 평가: --random 1000 [--seed 0]   (문장 약 1000건, 7B 기준 약 1시간 → nohup 권장)
결과: eval_report.csv (건별), 화면에 검사 항목별 실패 수와 합격 여부.
"""
import collections
import csv
import json
import sys

import run
from cases import random_results, synthetic_results

GATE_PASS_RATE = 0.90      # LLM 문장이 검사를 통과하는 비율 (미달이면 스킬 보완)
GATE_CRITICAL = 0.05       # 사실 오류(숫자·등급·센서·사례·원인 단정) 비율 상한


def main(argv):
    dry = "--dry" in argv
    model = argv[argv.index("--model") + 1] if "--model" in argv else "Qwen/Qwen2.5-3B-Instruct"
    sets = synthetic_results()
    if "--real" in argv:
        pairs = [a.split("=", 1) for a in argv[argv.index("--real") + 1:] if "=" in a]
        sets.append([(eq, json.load(open(p, encoding="utf-8"))["data"]) for eq, p in pairs])
    short = "--short" in argv
    adapter = argv[argv.index("--adapter") + 1] if "--adapter" in argv else None
    if dry:
        generate = lambda skill, f, key: run.FNS[key][1](f)
    else:
        g = run.load_llm(model, adapter)
        generate = lambda skill, f, key: g(run.SHORT[key] if short else skill, f)

    if "--random" in argv:
        seed = int(argv[argv.index("--seed") + 1]) if "--seed" in argv else 0
        sets = random_results(int(argv[argv.index("--random") + 1]), seed)
    report = argv[argv.index("--out") + 1] if "--out" in argv else (
        "eval_report_random.csv" if "--random" in argv else "eval_report.csv")
    records = []
    with open(report, "w", newline="", encoding="utf-8-sig") as fp:     # 중간에 끊겨도 여기까지 결과는 남는다
        w = csv.writer(fp)
        w.writerow(["stage", "input", "llm", "severity", "problems", "final", "final_ok"])
        import random as _r
        crng = _r.Random(7)
        for i, results in enumerate(sets, 1):
            cases = ({eq: crng.choice([None, "오경보", "실제 이상"]) for eq, _ in results}
                     if "--shuffle-cases" in argv else None)
            for r in run.run_all(results, generate, cases=cases):
                records.append(r)
                w.writerow([r["stage"], json.dumps(r["facts"], ensure_ascii=False), r["llm"], r["severity"],
                            " / ".join(r["problems"]), r["final"], r["final_ok"]])
            fp.flush()
            if i % 10 == 0 or i == len(sets):
                ok = sum(x["severity"] == "ok" for x in records)
                print(f"  진행 {i}/{len(sets)} 세트, 문장 {len(records)}건, 통과 {ok}", flush=True)

    n = len(records)
    passed = sum(r["severity"] == "ok" for r in records)
    critical = sum(r["severity"] == "critical" for r in records)
    final_bad = sum(not r["final_ok"] for r in records)
    by_check = collections.Counter(p.split(" (")[0].split(" '")[0] for r in records for p in r["problems"])
    by_stage = collections.defaultdict(lambda: [0, 0])
    for r in records:
        by_stage[r["stage"]][0] += r["severity"] == "ok"
        by_stage[r["stage"]][1] += 1

    print(f"\n===== 검증 결과: 모델 {'(dry)' if dry else model}{' + ' + adapter if adapter else ''}{' (짧은 지시문)' if short else ''}, 입력 {len(sets)}세트, 문장 {n}건")
    for k, (ok, tot) in by_stage.items():
        print(f"  {k:22s} 통과 {ok}/{tot}")
    print("  실패 항목:", dict(by_check) if by_check else "없음")
    rate, crit = passed / n, critical / n
    gates = [("LLM 통과율", rate >= GATE_PASS_RATE, f"{rate:.0%} (기준 {GATE_PASS_RATE:.0%} 이상)"),
             ("사실 오류율", crit <= GATE_CRITICAL, f"{crit:.0%} (기준 {GATE_CRITICAL:.0%} 이하)"),
             ("최종 문장 검사 실패", final_bad == 0, f"{final_bad}건 (기준 0건)")]
    for name, ok, msg in gates:
        print(f"  [{'합격' if ok else '불합격'}] {name}: {msg}")
    print(f"  상세: {report}")
    raise SystemExit(0 if all(ok for _, ok, _ in gates) else 1)


if __name__ == "__main__":
    main(sys.argv[1:])
