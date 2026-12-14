"""단계별 스킬 데모. 하네스는 공통(입력 축약 → 스킬 → 생성 → 단계별 검사 → 실패 시 템플릿), 스킬·검사만 단계마다 다르다.

실행 (학과 GPU 서버, 이 폴더에서):
  CUDA_VISIBLE_DEVICES=1 python run.py 1호기=pred_1.json 2호기=pred_2.json 3호기=pred_3.json
  모델 바꾸기: 끝에 --model Qwen/Qwen2.5-7B-Instruct
  모델 없이 흐름만 확인: --dry
pred_N.json 은 AI 서버 /internal/predict 응답 그대로({"data": {...}}).
"""
import json
import os
import re
import sys

LEVEL_KO = {"DANGER": "위험", "WARNING": "주의", "NORMAL": "정상", "UNANALYZED": "미분석"}
ORDER = ["DANGER", "WARNING", "NORMAL", "UNANALYZED"]
SENSORS = ["TP2", "TP3", "H1", "DV_pressure", "Reservoirs", "Oil_temperature", "Motor_current"]
PAST_CASES = {"2호기": "오경보", "3호기": "실제 이상"}          # skills/03 5장 표와 같게 유지
SKILLS_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "skills")
COMMON_BANNED = ["물론", "고장입니다", "원인은", "누설입니다"]


def hm(minutes):
    m = round(minutes)
    if m < 60:
        return f"{m}분"
    return f"{m // 60}시간" if m % 60 == 0 else f"{m // 60}시간 {m % 60}분"   # "3시간 0분" 대신 "3시간"


def sentences(text):
    return [x for x in re.split(r"(?<=[.!?])\s+", text.strip()) if x]


def common_problems(text, allowed_numbers_text, allowed_sensors, n_sent):
    p = []
    if re.search(r"[\u4e00-\u9fff\u3040-\u30ff]", text):      # 한자·일본어 섞임
        p.append("한국어가 아닌 글자 섞임")
    for b in COMMON_BANNED:
        if b in text:
            p.append(f"금지 표현 '{b}'")
    for s in SENSORS:
        if s in text and s not in allowed_sensors:
            p.append(f"입력에 없는 센서 {s}")
    stripped = text
    for name in SENSORS:                                 # TP2·TP3·H1 안의 숫자는 숫자 검사에서 뺀다
        stripped = stripped.replace(name, "")
    for n in re.findall(r"\d+", stripped):
        if n not in allowed_numbers_text:
            p.append(f"입력에 없는 숫자 {n}")
    k = len(sentences(text))
    if k != n_sent or "\n" in text.strip():
        p.append(f"형식 위반 ({k}문장, {n_sent}문장이어야 함)")
    return p


# ---------- 단계 02: 센서 설명 ----------
def s02_inputs(eq, d):
    rows = [r for r in (d.get("sensor_results") or []) if r["status"] == "anomaly"]
    rows.sort(key=lambda r: -r["alarm_minutes"])
    return [{"equipment": eq, "sensor": r["sensor"], "over_text": hm(r["alarm_minutes"])} for r in rows]


def s02_check(text, f):
    p = common_problems(text, f["over_text"], [f["sensor"]], 2)
    if f["sensor"] not in text:
        p.append("센서 이름 없음")
    if f["over_text"] not in text:
        p.append("시간이 입력과 다름")
    return p


def s02_template(f):
    return f"{f['sensor']}는 설비 경보 중 {f['over_text']} 동안 기준을 넘었습니다. 센서 그래프를 확인해 주세요."


# ---------- 단계 03: 설비 브리핑 ----------
_NO = object()


def s03_inputs(eq, d, past_case=_NO):
    """past_case를 주면 그 값(사람 판정에서 온 값, 없으면 None)을 쓰고, 안 주면 고정 사례표(평가용)를 쓴다."""
    sens = [r for r in (d.get("sensor_results") or []) if r["status"] == "anomaly"]
    sens.sort(key=lambda r: -r["alarm_minutes"])
    level = d["level"]
    return [{"equipment": eq, "level_ko": LEVEL_KO[level],
             "alarm_text": hm((d.get("alarm_hours") or 0) * 60) if level != "UNANALYZED" else None,
             "reason": d.get("failure_reason"),
             "sensors": [r["sensor"] for r in sens[:3]],
             "past_case": PAST_CASES.get(eq) if past_case is _NO else past_case}]


def s03_check(text, f):
    if f["level_ko"] == "미분석":
        return [] if "분석하지 못했습니다" in text else ["미분석 문구 없음"]
    p = common_problems(text, f["equipment"] + f["alarm_text"], f["sensors"], 3)
    if f["level_ko"] not in text:
        p.append("등급 단어 없음")
    for other in set(LEVEL_KO.values()) - {f["level_ko"]}:
        if other in text:
            p.append(f"다른 등급 '{other}'")
    if f["alarm_text"] not in text:
        p.append("경보 시간이 입력과 다름")
    wrong = {"오경보": "실제 이상", "실제 이상": "오경보"}
    if f["past_case"] and "사례" in text and (f["past_case"] not in text or wrong[f["past_case"]] in text):
        p.append(f"과거 판정을 잘못 인용 (원래 '{f['past_case']}')")
    if f["past_case"] == "실제 이상" and "가동 기록" in text:
        p.append("실제 이상 사례에 오경보용 안내('가동 기록')")
    if f["past_case"] == "오경보" and "정비 이력" in text:
        p.append("오경보 사례에 실제 이상용 안내('정비 이력')")
    if not f["past_case"] and "사례" in text:
        p.append("없는 과거 사례를 언급")
    return p


def s03_template(f):
    if f["level_ko"] == "미분석":
        return f"{f['equipment']}는 분석하지 못했습니다. 사유: {f['reason']}."
    s = ", ".join(f["sensors"])
    return (f"{f['equipment']}는 {f['level_ko']} 등급이며 하루 경보 시간은 {f['alarm_text']}입니다. "
            + (f"기준을 넘은 센서는 {s}입니다. " if s else "기준을 넘은 센서는 없습니다. ")
            + "센서 그래프를 확인해 주세요.")


# ---------- 단계 04: 전체 요약 ----------
def s04_inputs(all_results):
    items = sorted(all_results, key=lambda x: (ORDER.index(x[1]["level"]),        # 등급 → 경보 긴 순 → 설비 번호
                                               -(x[1].get("alarm_hours") or 0), x[0]))
    rows = [{"equipment": eq, "level_ko": LEVEL_KO[d["level"]],
             "alarm_text": hm((d.get("alarm_hours") or 0) * 60) if d["level"] != "UNANALYZED" else "미분석"}
            for eq, d in items]
    counts = [f"{LEVEL_KO[l]} {sum(1 for _, d in items if d['level'] == l)}대"
              for l in ORDER if any(d["level"] == l for _, d in items)]
    return [{"count": len(rows), "counts_text": ", ".join(counts), "items": rows}]


def s04_check(text, f):
    nums = str(f["count"]) + f["counts_text"] + "".join(r["equipment"] + r["alarm_text"] for r in f["items"])
    p = common_problems(text, nums, [], 3 if f["count"] > 1 else 2)      # 설비 1대면 2문장
    pos = []
    for r in f["items"]:
        i = text.find(r["equipment"])
        if i < 0:
            p.append(f"{r['equipment']} 빠짐")
        pos.append(i)
    if all(i >= 0 for i in pos) and pos != sorted(pos):
        p.append("설비 순서가 우선순위와 다름")
    if f["counts_text"] not in text:
        p.append("등급별 개수가 입력과 다름")
    return p


def s04_template(f):
    first, rest = f["items"][0], f["items"][1:]
    tail = ", ".join(f"{r['equipment']}({r['level_ko']}, {r['alarm_text']})" for r in rest)
    return (f"오늘 설비 {f['count']}대를 분석했으며 {f['counts_text']}입니다. "
            f"가장 먼저 {first['level_ko']} 등급인 {first['equipment']}(경보 {first['alarm_text']})를 확인해 주세요. "
            + (f"나머지는 {tail}입니다." if rest else "").rstrip())


STAGES = [("02_sensor_explain", "센서 설명"), ("03_equipment_brief", "설비 브리핑"), ("04_session_summary", "전체 요약")]


# 파인튜닝 모델용 짧은 지시문. 스킬 전문 대신 이것만 주고, 형식은 학습으로 익히게 한다.
SHORT = {"02_sensor_explain": "공기압축기 센서 설명. 입력 JSON을 정해진 형식의 한국어 2문장으로 쓴다.",
         "03_equipment_brief": "공기압축기 설비 하루 브리핑. 입력 JSON을 정해진 형식의 한국어 3문장으로 쓴다.",
         "04_session_summary": "공기압축기 전체 요약. 입력 JSON을 정해진 형식의 한국어 문장으로 쓴다."}


def load_llm(model_name, adapter=None):
    import torch.utils._pytree as p
    if not hasattr(p, "register_pytree_node"):          # torch 2.1 + transformers 4.57 우회 (서버 환경은 그대로)
        def _compat(cls, flatten_fn, unflatten_fn, **kwargs):
            return p._register_pytree_node(cls, flatten_fn, unflatten_fn)
        p.register_pytree_node = _compat
    import torch
    from transformers import AutoModelForCausalLM, AutoTokenizer
    tok = AutoTokenizer.from_pretrained(model_name)
    model = AutoModelForCausalLM.from_pretrained(model_name, dtype=torch.float16).cuda()
    if adapter:                                          # 파인튜닝한 LoRA 어댑터
        from peft import PeftModel
        model = PeftModel.from_pretrained(model, adapter).cuda()
    model.eval()

    def generate(skill, facts):
        msg = [{"role": "system", "content": skill},
               {"role": "user", "content": "입력:\n" + json.dumps(facts, ensure_ascii=False)}]
        enc = tok.apply_chat_template(msg, add_generation_prompt=True, return_tensors="pt", return_dict=True)
        enc = {k: v.cuda() for k, v in enc.items()}
        out = model.generate(**enc, max_new_tokens=220, do_sample=False, pad_token_id=tok.eos_token_id)
        return tok.decode(out[0][enc["input_ids"].shape[1]:], skip_special_tokens=True).strip()
    return generate


MINOR = ("형식 위반",)                                     # 나머지는 모두 사실 오류(치명)


def severity(problems):
    if not problems:
        return "ok"
    return "minor" if all(p.startswith(MINOR) for p in problems) else "critical"


FNS = {"02_sensor_explain": (s02_check, s02_template), "03_equipment_brief": (s03_check, s03_template),
       "04_session_summary": (s04_check, s04_template)}


def build_jobs(results, cases=None):
    """cases를 주면 설비별 과거 사례를 그 값으로 쓴다 (사람 판정에서 온 값 흉내). 안 주면 고정 사례표."""
    s03 = (lambda eq, d: s03_inputs(eq, d)) if cases is None else (lambda eq, d: s03_inputs(eq, d, past_case=cases.get(eq)))
    return {"02_sensor_explain": [f for eq, d in results for f in s02_inputs(eq, d)],
            "03_equipment_brief": [f for eq, d in results for f in s03(eq, d)],
            "04_session_summary": s04_inputs(results)}


def run_all(results, generate, skills_dir=SKILLS_DIR, cases=None):
    """공통 하네스. 단계별로 스킬 → 생성 → 검사 → (실패 시) 템플릿. 기록을 돌려준다."""
    records = []
    jobs = build_jobs(results, cases)
    for key, title in STAGES:
        skill = open(f"{skills_dir}/{key}.md", encoding="utf-8").read()
        check, template = FNS[key]
        for f in jobs[key]:
            text = generate(skill, f, key)
            probs = check(text, f)
            final = text if not probs else template(f)
            records.append({"stage": key, "title": title, "facts": f, "llm": text, "problems": probs,
                            "severity": severity(probs), "final": final, "fallback": bool(probs),
                            "final_ok": not check(final, f)})          # 대체 문장도 다시 검사
    return records


def main(argv):
    dry = "--dry" in argv
    model_name = argv[argv.index("--model") + 1] if "--model" in argv else "Qwen/Qwen2.5-3B-Instruct"
    pairs = [a.split("=", 1) for a in argv if "=" in a and not a.startswith("--")]
    results = [(eq, json.load(open(path, encoding="utf-8"))["data"]) for eq, path in pairs]
    if dry:
        generate = lambda skill, f, key: FNS[key][1](f)
    else:
        g = load_llm(model_name)
        generate = lambda skill, f, key: g(skill, f)
    records = run_all(results, generate)
    cur = None
    for r in records:
        if r["stage"] != cur:
            cur = r["stage"]
            print(f"\n################ 단계 {cur[:2]}: {r['title']}")
        f = r["facts"]
        print(f"\n--- {f.get('equipment', '전체')} {f.get('sensor', '')}".rstrip())
        print("[LLM]", r["llm"])
        print("[검사]", "통과" if not r["problems"] else " / ".join(r["problems"]))
        print("[최종]", r["final"] + ("  ← 템플릿으로 대체" if r["fallback"] else ""))
    n = len(records); ok = sum(not r["fallback"] for r in records)
    bad_final = sum(not r["final_ok"] for r in records)
    print(f"\n======== 모델 {'(dry)' if dry else model_name}: LLM 문장 검사 통과 {ok}/{n}, "
          f"통과 못 한 {n - ok}건은 템플릿으로 대체, 최종 문장 검사 실패 {bad_final}건")


if __name__ == "__main__":
    main(sys.argv[1:])
