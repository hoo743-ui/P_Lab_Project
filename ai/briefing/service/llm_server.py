"""학과 GPU 서버에서 도는 LLM 생성 API (팀 서비스 포트 60020). 표준 라이브러리만 사용.
  POST /generate  헤더 X-Internal-Token, 본문 {"stage": "03_equipment_brief", "facts": {...}} → {"text": "..."}
  GET  /health
판정·검사는 하지 않는다. 스킬대로 문장만 만들고, 검사는 EC2 워커가 한다.

실행 (ai/briefing 폴더에서):
  export LLM_TOKEN=<임의의 긴 문자열>      # EC2 .env의 LLM_TOKEN과 같은 값. 파일·레포에 적지 않는다
  CUDA_VISIBLE_DEVICES=1 nohup python service/llm_server.py > llm_server.log 2>&1 &
  모델 없이 흐름만: python service/llm_server.py --dry
"""
import hmac
import json
import os
import sys
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

sys.path.insert(0, os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
import run  # noqa: E402

PORT = int(os.getenv("LLM_PORT", "60020"))
TOKEN = os.getenv("LLM_TOKEN", "")
MODEL = os.getenv("LLM_MODEL", "Qwen/Qwen2.5-7B-Instruct")
ADAPTER = os.getenv("LLM_ADAPTER") or None        # 파인튜닝 어댑터 경로 (있으면 짧은 지시문을 씀)
SHORT = bool(ADAPTER) or os.getenv("LLM_SHORT") == "1"
STAGES = {k for k, _ in run.STAGES}
SKILLS = ({k: run.SHORT[k] for k in STAGES} if SHORT
          else {k: open(os.path.join(run.SKILLS_DIR, f"{k}.md"), encoding="utf-8").read() for k in STAGES})
LOCK = threading.Lock()          # GPU 하나: 한 번에 한 건씩
DRY = "--dry" in sys.argv
GEN = None if DRY else run.load_llm(MODEL, ADAPTER)


class Handler(BaseHTTPRequestHandler):
    def _send(self, code, body):
        data = json.dumps(body, ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type", "application/json; charset=utf-8")
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def do_GET(self):
        if self.path == "/health":
            return self._send(200, {"status": "ok", "model": "dry" if DRY else MODEL,
                                    "adapter": os.path.basename(ADAPTER) if ADAPTER else None, "short_prompt": SHORT})
        self._send(404, {"error": "not_found"})

    def do_POST(self):
        if self.path != "/generate":
            return self._send(404, {"error": "not_found"})
        if not TOKEN or not hmac.compare_digest(self.headers.get("X-Internal-Token", ""), TOKEN):
            return self._send(401, {"error": "unauthorized"})
        n = int(self.headers.get("Content-Length", "0"))
        if n <= 0 or n > 20_000:
            return self._send(413, {"error": "bad_size"})
        try:
            req = json.loads(self.rfile.read(n))
            stage, facts = req["stage"], req["facts"]
            assert stage in STAGES and isinstance(facts, dict)
        except Exception:
            return self._send(400, {"error": "bad_request"})
        with LOCK:
            text = run.FNS[stage][1](facts) if DRY else GEN(SKILLS[stage], facts)
        self._send(200, {"text": text})

    def log_message(self, fmt, *args):          # 요청 본문은 남기지 않음
        sys.stderr.write("%s %s\n" % (self.log_date_time_string(), fmt % args))


if __name__ == "__main__":
    if not TOKEN:
        sys.exit("LLM_TOKEN 환경변수가 없습니다")
    print(f"LLM 서버 시작 :{PORT} ({'dry' if DRY else MODEL}{' + ' + ADAPTER if ADAPTER else ''})", flush=True)
    ThreadingHTTPServer(("0.0.0.0", PORT), Handler).serve_forever()
