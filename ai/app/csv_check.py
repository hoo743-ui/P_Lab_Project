"""업로드 CSV 기본 검사. mock과 실제 추론이 같이 쓴다."""
import csv
import io
from dataclasses import dataclass
from datetime import datetime, timezone
from statistics import median
from typing import List

# MetroPT-3 센서 15개 (모델 입력 순서)
SENSORS = [
    "TP2", "TP3", "H1", "DV_pressure", "Reservoirs", "Oil_temperature", "Motor_current",
    "COMP", "DV_eletric", "Towers", "MPG", "LPS", "Pressure_switch", "Oil_level", "Caudal_impulses",
]
REQUIRED = ["timestamp"] + SENSORS

# 원본 측정 간격은 약 10초. 모델은 60행(=10분)을 한 묶음으로 보므로 간격이 다르면 결과가 틀린다.
MIN_INTERVAL_SEC = 8
MAX_INTERVAL_SEC = 12


class CsvError(Exception):
    def __init__(self, code: str, message: str):
        super().__init__(message)
        self.code = code
        self.message = message


@dataclass
class CsvInfo:
    start: datetime
    end: datetime
    n_rows: int
    interval_sec: float


def _parse_time(value: str) -> datetime:
    t = datetime.fromisoformat(value.strip().replace("Z", "+00:00"))
    return t.replace(tzinfo=timezone.utc) if t.tzinfo is None else t.astimezone(timezone.utc)


def check_csv(body: bytes) -> CsvInfo:
    try:
        text = body.decode("utf-8-sig")
    except UnicodeDecodeError:
        raise CsvError("invalid_encoding", "CSV는 UTF-8이어야 합니다")

    reader = csv.reader(io.StringIO(text))
    header = [h.strip() for h in next(reader, [])]
    missing = [c for c in REQUIRED if c not in header]
    if missing:
        raise CsvError("missing_columns", "필수 열이 없습니다: " + ", ".join(missing))

    ts_idx = header.index("timestamp")
    times: List[datetime] = []
    for line_no, row in enumerate(reader, start=2):
        if not row or not any(cell.strip() for cell in row):
            continue
        try:
            times.append(_parse_time(row[ts_idx]))
        except (ValueError, IndexError):
            raise CsvError("invalid_timestamp", "{}번째 줄의 timestamp를 읽을 수 없습니다".format(line_no))

    if len(times) < 2:
        raise CsvError("empty_body", "데이터 행이 없습니다")

    diffs = [(b - a).total_seconds() for a, b in zip(times, times[1:])]
    if any(d <= 0 for d in diffs):
        raise CsvError("invalid_interval", "timestamp가 시간순이 아니거나 중복이 있습니다")
    interval = median(diffs)
    if not MIN_INTERVAL_SEC <= interval <= MAX_INTERVAL_SEC:
        raise CsvError("invalid_interval", "측정 간격이 {:.0f}초입니다. 약 10초(8~12초)여야 합니다".format(interval))

    return CsvInfo(start=times[0], end=times[-1], n_rows=len(times), interval_sec=interval)
