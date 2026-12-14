"""평가용 입력 세트. AI 서버 응답 형식을 흉내 낸 가짜 결과로, 경계값과 드문 경우를 일부러 넣는다."""
SENSORS = ["TP2", "TP3", "H1", "DV_pressure", "Reservoirs", "Oil_temperature", "Motor_current"]


def pred(level, alarm_minutes, anomaly=None, reason=None):
    anomaly = anomaly or {}
    if level == "UNANALYZED":
        sr = [{"sensor": s, "status": "unanalyzed", "alarm_minutes": None, "failure_reason": reason} for s in SENSORS]
        return {"level": level, "alarm_hours": None, "failure_reason": reason, "sensor_results": sr}
    sr = [{"sensor": s, "status": "anomaly" if s in anomaly else "normal",
           "alarm_minutes": anomaly.get(s, 2.0), "failure_reason": None} for s in SENSORS]
    return {"level": level, "alarm_hours": alarm_minutes / 60, "failure_reason": None, "sensor_results": sr}


def synthetic_results():
    """세트마다 설비 여러 대. 2호기=오경보 사례, 3호기=실제 이상 사례, 4·5호기=사례 없음."""
    return [
        # 기본: 시연과 같은 구성
        [("1호기", pred("NORMAL", 28)), ("2호기", pred("WARNING", 73, {"DV_pressure": 73, "TP3": 70})),
         ("3호기", pred("DANGER", 827, {"TP3": 827, "DV_pressure": 827, "Reservoirs": 600}))],
        # 경계값: 29분(정상), 30분(주의), 179분(주의), 180분(위험), 1분, 24시간
        [("4호기", pred("NORMAL", 29)), ("5호기", pred("WARNING", 30, {"H1": 30}))],
        [("2호기", pred("WARNING", 179, {"Motor_current": 179})), ("3호기", pred("DANGER", 180, {"TP2": 180}))],
        [("4호기", pred("NORMAL", 1)), ("5호기", pred("DANGER", 1440, {s: 1440 for s in SENSORS}))],
        # 미분석, 센서 없이 주의, 사례 없는 위험
        [("1호기", pred("UNANALYZED", 0, reason="sensor_frozen")), ("4호기", pred("WARNING", 95)),
         ("5호기", pred("DANGER", 300, {"Oil_temperature": 250, "Reservoirs": 61}))],
        # 설비 1대만
        [("3호기", pred("DANGER", 600, {"DV_pressure": 600}))],
    ]


def random_results(target_sentences, seed=0):
    """무작위 세트를 문장 수가 target에 닿을 때까지 만든다. 같은 seed면 항상 같은 세트."""
    import random

    import run
    rng = random.Random(seed)
    sets, n = [], 0
    while n < target_sentences:
        k = rng.randint(1, 4)
        names = rng.sample([f"{i}호기" for i in range(1, 10)], k)
        results = []
        for eq in names:
            r = rng.random()
            if r < 0.05:
                results.append((eq, pred("UNANALYZED", 0, reason=rng.choice(["sensor_frozen", "insufficient_data"]))))
                continue
            if r < 0.40:
                level, minutes = "NORMAL", rng.randint(0, 29)
            elif r < 0.75:
                level, minutes = "WARNING", rng.randint(30, 179)
            else:
                level, minutes = "DANGER", rng.randint(180, 1440)
            anomaly = {}
            if minutes >= 30:
                for s in rng.sample(SENSORS, rng.randint(0, 7 if level == "DANGER" else 4)):
                    anomaly[s] = rng.randint(30, minutes)
            results.append((eq, pred(level, minutes, anomaly)))
        sets.append(results)
        n += sum(len(v) for v in run.build_jobs(results).values())
    return sets
