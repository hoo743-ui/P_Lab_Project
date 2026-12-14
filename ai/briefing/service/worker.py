"""EC2에서 도는 AI 설명 워커. 프론트·백엔드 코드는 건드리지 않고, DB에 원래 설계된 칸만 채운다.
  analysis_results.ai_explanation / explanation_status   (설비 브리핑, 스킬 03)
  sensor_results.ai_explanation / explanation_status     (이상 센서 설명, 스킬 02. 정상 센서는 설명 없음 = FAILED)
  analysis_sessions.ai_summary / summary_status          (전체 요약, 스킬 04. 세션의 설비가 모두 끝났을 때)
하네스: DB 결과 → 입력 축약 → 학과 서버 LLM → 검사(run.py) → 통과면 SUCCESS, 아니면 FAILED.
사람 판정 → 사례: 같은 설비의 지난 분석에서 사람이 내린 판정(judgments)을 읽어 브리핑의 과거 사례로 쓴다 (읽기만 함).
기록: 모든 생성 결과를 BRIEF_LOG(기본 briefing_log.jsonl)에 남긴다. 검사 통과 쌍 = 다음 파인튜닝 데이터.
LLM 서버가 안 되면 PENDING으로 두고 다음 주기에 다시 시도한다 (3번 실패하면 FAILED).

환경변수: DB_HOST DB_PORT MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD LLM_URL LLM_TOKEN [WORKER_INTERVAL]
"""
import json
import os
import sys
import time
import urllib.request

import pymysql

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import run  # noqa: E402

LLM_URL = os.environ["LLM_URL"].rstrip("/")
LLM_TOKEN = os.environ["LLM_TOKEN"]
INTERVAL = int(os.getenv("WORKER_INTERVAL", "5"))
RETRY = {}
LOG_PATH = os.getenv("BRIEF_LOG", "briefing_log.jsonl")     # 나중 학습용 기록 (EC2에만 저장)


def decide_case(rows):
    """같은 설비의 가장 최근 과거 분석에서, AI가 이상이라 한 센서에 대한 사람 판정 → 사례.
    하나라도 실제 이상이면 '실제 이상', 전부 정상이면 '오경보', 판정이 없으면 None."""
    if not rows:
        return None
    latest = max(r["data_date"] for r in rows)
    verdicts = [r["judgment"] for r in rows if r["data_date"] == latest]
    if "ACTUAL_ANOMALY" in verdicts:
        return "실제 이상"
    if verdicts and all(v == "NORMAL" for v in verdicts):
        return "오경보"
    return None


def past_case(cur, equipment_id, data_date):
    cur.execute("SELECT s.data_date, j.judgment FROM judgments j "
                "JOIN sensor_results sr ON sr.sensor_result_id=j.sensor_result_id "
                "JOIN analysis_results r ON r.result_id=sr.result_id "
                "JOIN analysis_sessions s ON s.session_id=r.session_id "
                "WHERE r.equipment_id=%s AND s.data_date < %s AND LOWER(sr.ai_status)='anomaly'",
                (equipment_id, data_date))
    return decide_case(cur.fetchall())


def record(stage, facts, text, probs):
    """입력 → LLM 문장 → 검사 결과를 한 줄씩 남긴다. 검사 통과 쌍은 나중에 파인튜닝 데이터가 된다."""
    try:
        with open(LOG_PATH, "a", encoding="utf-8") as fp:
            fp.write(json.dumps({"at": time.strftime("%Y-%m-%dT%H:%M:%S"), "stage": stage, "facts": facts,
                                 "llm": text, "problems": probs, "passed": not probs},
                                ensure_ascii=False, default=str) + "\n")
    except OSError as e:
        log("기록 실패:", e)


def log(*a):
    print(time.strftime("%H:%M:%S"), *a, flush=True)


def db():
    return pymysql.connect(host=os.environ["DB_HOST"], port=int(os.getenv("DB_PORT", "3306")),
                           user=os.environ["MYSQL_USER"], password=os.environ["MYSQL_PASSWORD"],
                           database=os.environ["MYSQL_DATABASE"], charset="utf8mb4", autocommit=True,
                           cursorclass=pymysql.cursors.DictCursor)


def llm(stage, facts):
    body = json.dumps({"stage": stage, "facts": facts}, ensure_ascii=False).encode()
    req = urllib.request.Request(LLM_URL + "/generate", data=body, method="POST",
                                 headers={"Content-Type": "application/json", "X-Internal-Token": LLM_TOKEN})
    with urllib.request.urlopen(req, timeout=120) as r:
        return json.loads(r.read())["text"]


def harness(stage, facts):
    """(문장, 문제 목록). 검사 통과한 문장만 쓴다."""
    text = llm(stage, facts)
    probs = run.FNS[stage][0](text, facts)
    record(stage, facts, text, probs)
    return text, probs


def as_pred(row, sensors):
    """DB 행 → AI 응답과 같은 모양 (run.py 입력 함수 재사용)."""
    return {"level": (row["risk_level"] or "UNANALYZED").upper(), "alarm_hours": row["alarm_hours"],
            "failure_reason": row["failure_reason"] or row["unanalyzed_reason"],
            "sensor_results": [{"sensor": s["sensor_name"], "status": (s["ai_status"] or "").lower(),
                                "alarm_minutes": s["ai_alarm_minutes"]} for s in sensors]}


def do_result(cur, row):
    cur.execute("SELECT sensor_result_id, sensor_name, ai_status, ai_alarm_minutes FROM sensor_results "
                "WHERE result_id=%s", (row["result_id"],))
    sensors = cur.fetchall()
    eq, pred = row["equipment_name"], as_pred(row, sensors)

    by_name = {s["sensor_name"]: s["sensor_result_id"] for s in sensors}
    for f in run.s02_inputs(eq, pred):                                  # 이상 센서 설명
        text, probs = harness("02_sensor_explain", f)
        ok = not probs
        cur.execute("UPDATE sensor_results SET ai_explanation=%s, explanation_status=%s "
                    "WHERE sensor_result_id=%s AND explanation_status='PENDING'",
                    (text if ok else None, "SUCCESS" if ok else "FAILED", by_name[f["sensor"]]))
        log(f"  센서 {eq} {f['sensor']}: {'SUCCESS' if ok else 'FAILED ' + ' / '.join(probs)}")
    cur.execute("UPDATE sensor_results SET explanation_status='FAILED' WHERE result_id=%s "
                "AND explanation_status='PENDING'", (row["result_id"],))       # 정상 센서: 설명 없음

    pc = past_case(cur, row["equipment_id"], row["data_date"])            # 사람 판정 → 사례 (없으면 None)
    f = run.s03_inputs(eq, pred, past_case=pc)[0]                       # 설비 브리핑 (마지막에 써야 재시도 단위가 맞음)
    text, probs = harness("03_equipment_brief", f)
    ok = not probs
    cur.execute("UPDATE analysis_results SET ai_explanation=%s, explanation_status=%s "
                "WHERE result_id=%s AND status='COMPLETED' AND explanation_status='PENDING'",
                (text if ok else None, "SUCCESS" if ok else "FAILED", row["result_id"]))
    log(f"설비 {eq} (result {row['result_id']}): {'SUCCESS' if ok else 'FAILED ' + ' / '.join(probs)}")


def do_summary(cur, session_id):
    cur.execute("SELECT r.result_id, e.equipment_name, r.risk_level, r.alarm_hours, r.failure_reason, "
                "r.unanalyzed_reason FROM analysis_results r JOIN equipments e ON e.equipment_id=r.equipment_id "
                "WHERE r.session_id=%s", (session_id,))
    rows = cur.fetchall()
    results = [(r["equipment_name"], as_pred(r, [])) for r in rows]
    f = run.s04_inputs(results)[0]
    text, probs = harness("04_session_summary", f)
    ok = not probs
    cur.execute("UPDATE analysis_sessions SET ai_summary=%s, summary_status=%s "
                "WHERE session_id=%s AND summary_status='PENDING'",
                (text if ok else None, "SUCCESS" if ok else "FAILED", session_id))
    log(f"세션 {session_id} 요약: {'SUCCESS' if ok else 'FAILED ' + ' / '.join(probs)}")


def tick(conn):
    with conn.cursor() as cur:
        cur.execute("SELECT r.result_id, r.session_id, r.equipment_id, s.data_date, e.equipment_name, r.risk_level, "
                    "r.alarm_hours, r.failure_reason, r.unanalyzed_reason FROM analysis_results r "
                    "JOIN equipments e ON e.equipment_id=r.equipment_id "
                    "JOIN analysis_sessions s ON s.session_id=r.session_id "
                    "WHERE r.status='COMPLETED' AND r.explanation_status='PENDING' ORDER BY r.result_id LIMIT 5")
        for row in cur.fetchall():
            key = ("r", row["result_id"])
            try:
                do_result(cur, row)
                RETRY.pop(key, None)
            except (OSError, ValueError, KeyError) as e:                # LLM 서버 연결 실패 등
                RETRY[key] = RETRY.get(key, 0) + 1
                log(f"설비 result {row['result_id']} 재시도 {RETRY[key]}/3: {e}")
                if RETRY[key] >= 3:
                    cur.execute("UPDATE analysis_results SET explanation_status='FAILED' WHERE result_id=%s",
                                (row["result_id"],))
                    cur.execute("UPDATE sensor_results SET explanation_status='FAILED' WHERE result_id=%s "
                                "AND explanation_status='PENDING'", (row["result_id"],))
        # 설비가 모두 끝났고(분석 완료 + 설명 처리 완료) 요약이 아직인 세션
        cur.execute("SELECT s.session_id FROM analysis_sessions s WHERE s.summary_status='PENDING' "
                    "AND EXISTS (SELECT 1 FROM analysis_results r WHERE r.session_id=s.session_id) "
                    "AND NOT EXISTS (SELECT 1 FROM analysis_results r WHERE r.session_id=s.session_id "
                    "AND (r.status<>'COMPLETED' OR r.explanation_status='PENDING')) LIMIT 3")
        for s in cur.fetchall():
            key = ("s", s["session_id"])
            try:
                do_summary(cur, s["session_id"])
                RETRY.pop(key, None)
            except (OSError, ValueError, KeyError) as e:
                RETRY[key] = RETRY.get(key, 0) + 1
                log(f"세션 {s['session_id']} 재시도 {RETRY[key]}/3: {e}")
                if RETRY[key] >= 3:
                    cur.execute("UPDATE analysis_sessions SET summary_status='FAILED' WHERE session_id=%s",
                                (s["session_id"],))


def main():
    log(f"워커 시작: LLM {LLM_URL}, {INTERVAL}초 간격")
    while True:
        try:
            conn = db()
            while True:
                tick(conn)
                time.sleep(INTERVAL)
        except pymysql.MySQLError as e:
            log("DB 오류, 10초 뒤 재연결:", e)
            time.sleep(10)


if __name__ == "__main__":
    main()
