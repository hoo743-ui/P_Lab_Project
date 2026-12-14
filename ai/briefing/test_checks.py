"""검사기 자체를 검사한다 (GPU·모델 불필요, 어디서나 실행).
  python test_checks.py
1) 실제로 겪은 실수와 일부러 만든 실수를 검사기가 잡는지
2) 맞는 문장을 잘못 막지 않는지
3) 실패 시 쓰는 템플릿이 모든 입력에서 자기 검사를 통과하는지 (대체 문장이 틀리면 안전장치가 아님)
"""
import itertools

import run
from cases import synthetic_results

F2 = {"equipment": "2호기", "level_ko": "주의", "alarm_text": "1시간 13분", "reason": None,
      "sensors": ["DV_pressure", "TP3", "Reservoirs"], "past_case": "오경보"}
F3 = {**F2, "equipment": "3호기", "level_ko": "위험", "alarm_text": "13시간 47분", "past_case": "실제 이상"}
S = {"equipment": "3호기", "sensor": "TP2", "over_text": "31분"}

MUST_CATCH = [  # (설명, 검사 함수, 입력, 틀린 문장, 잡아야 할 문구) — 앞 4개는 실제로 겪은 실수
    ("0.5B: 없는 등급·목록", run.s03_check, F2, "물론입니다. 2호기 경보: 1시간 12분, 주의 등급 D (중요)\n- DV Pressure 이상", "형식 위반"),
    ("3B: 과거 판정 뒤집기", run.s03_check, F2, "2호기는 주의 등급이며 하루 경보 시간은 1시간 13분입니다. 기준을 넘은 센서는 DV_pressure, TP3, Reservoirs입니다. 과거 같은 센서 조합이 실제 이상으로 판정된 사례가 있습니다.", "과거 판정"),
    ("3B: 한자 섞임", run.s02_check, S, "TP2는 설비 경보 중 31분 동안 기준을 넘었습니다. 압축기 출구 압力 그래프를 확인해 주세요.", "한국어가 아닌"),
    ("7B: 실제 이상에 오경보용 안내", run.s03_check, F3, "3호기는 위험 등급이며 하루 경보 시간은 13시간 47분입니다. 기준을 넘은 센서는 DV_pressure, TP3, Reservoirs입니다. 과거 같은 설비의 비슷한 경보가 실제 이상으로 판정된 사례가 있으니 가동 기록과 함께 확인해 주세요.", "가동 기록"),
    ("숫자 바꿈", run.s03_check, F2, "2호기는 주의 등급이며 하루 경보 시간은 1시간 12분입니다. 기준을 넘은 센서는 DV_pressure입니다. 확인해 주세요.", "경보 시간"),
    ("다른 등급", run.s03_check, F2, "2호기는 위험 등급이며 하루 경보 시간은 1시간 13분입니다. 기준을 넘은 센서는 DV_pressure입니다. 확인해 주세요.", "다른 등급"),
    ("없는 센서", run.s03_check, F2, "2호기는 주의 등급이며 하루 경보 시간은 1시간 13분입니다. 기준을 넘은 센서는 Motor_current입니다. 확인해 주세요.", "입력에 없는 센서"),
    ("원인 단정", run.s02_check, S, "TP2는 설비 경보 중 31분 동안 기준을 넘었습니다. 밸브 누설입니다.", "금지 표현"),
    ("없는 사례 언급", run.s03_check, {**F2, "past_case": None}, "2호기는 주의 등급이며 하루 경보 시간은 1시간 13분입니다. 기준을 넘은 센서는 DV_pressure입니다. 비슷한 사례가 있습니다.", "없는 과거 사례"),
]

MUST_PASS = [
    ("7B 2호기 브리핑", run.s03_check, F2, "2호기는 주의 등급이며 하루 경보 시간은 1시간 13분입니다. 기준을 넘은 센서는 DV_pressure, TP3, Reservoirs입니다. 과거 같은 설비의 비슷한 경보가 오경보로 판정된 사례가 있으니 가동 기록과 함께 확인해 주세요."),
    ("센서 설명", run.s02_check, S, "TP2는 설비 경보 중 31분 동안 기준을 넘었습니다. 압축기 출구 압력 그래프를 확인해 주세요."),
]


def main():
    fail = 0
    for name, check, f, text, expect in MUST_CATCH:
        got = check(text, f)
        ok = any(expect in p for p in got)
        fail += not ok
        print(f"[{'OK ' if ok else 'FAIL'}] 잡아야 함: {name} → {got}")
    for name, check, f, text in MUST_PASS:
        got = check(text, f)
        fail += bool(got)
        print(f"[{'OK ' if not got else 'FAIL'}] 통과해야 함: {name} {got if got else ''}")
    order = [r["equipment"] for r in run.s04_inputs([("4호기", {"level": "DANGER", "alarm_hours": 16.7}),
                                                       ("7호기", {"level": "DANGER", "alarm_hours": 22.4}),
                                                       ("1호기", {"level": "WARNING", "alarm_hours": 1.8})])[0]["items"]]
    ok = order == ["7호기", "4호기", "1호기"]
    fail += not ok
    print(f"[{'OK ' if ok else 'FAIL'}] 같은 등급은 경보 긴 순: {order}")
    n = 0
    for results in synthetic_results():
        for key, jobs in run.build_jobs(results).items():
            check, template = run.FNS[key]
            for f in jobs:
                n += 1
                got = check(template(f), f)
                if got:
                    fail += 1
                    print(f"[FAIL] 템플릿이 자기 검사 실패: {key} {f} → {got}")
    print(f"[{'OK ' if fail == 0 else 'FAIL'}] 템플릿 자기 검사 {n}건")
    print(f"\n검사기 테스트: {'전부 통과' if fail == 0 else f'{fail}건 실패'}")
    raise SystemExit(1 if fail else 0)


if __name__ == "__main__":
    main()
