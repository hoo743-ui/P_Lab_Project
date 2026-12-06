"""AI 내부 API. Spring Boot만 호출한다 (외부 노출 없음).

- AI_MOCK=1 : 고정 형식의 가짜 결과 (모델 번들 없이 개발할 때)
- 그 외     : 시작할 때 BUNDLE_DIR의 번들을 한 번 읽어서 실제 추론. 번들이 없으면 503
"""
import hmac
import logging
import os
from contextlib import asynccontextmanager

from fastapi import FastAPI, Request
from fastapi.concurrency import run_in_threadpool
from fastapi.responses import JSONResponse

from app import mock
from app.csv_check import CsvError, check_csv

log = logging.getLogger("uvicorn.error")

MAX_BYTES = 20 * 1024 * 1024
CSV_TYPES = ("text/csv", "application/csv")


def mock_mode() -> bool:
    return os.getenv("AI_MOCK", "") == "1"


def load_model_bundle(app: FastAPI) -> None:
    app.state.bundle = None
    app.state.bundle_error = None
    if mock_mode():
        return
    try:
        from app.bundle import load_bundle
        app.state.bundle = load_bundle(os.getenv("BUNDLE_DIR", "/bundles"), os.getenv("BUNDLE_VERSION") or None)
        log.info("번들 적재: %s (임계값 %.5f)", app.state.bundle.version, app.state.bundle.threshold)
    except Exception as e:  # 번들이 없어도 서버는 뜬다. predict만 503
        app.state.bundle_error = str(e)
        log.warning("번들 적재 실패: %s", e)


@asynccontextmanager
async def lifespan(app: FastAPI):
    load_model_bundle(app)
    yield


app = FastAPI(title="P-Lab AI", docs_url="/internal/docs", openapi_url="/internal/openapi.json",
              lifespan=lifespan)


def error(status: int, code: str, message: str) -> JSONResponse:
    return JSONResponse(status_code=status, content={"error": {"code": code, "message": message}})


def token_ok(request: Request) -> bool:
    expected = os.getenv("INTERNAL_TOKEN", "")
    if not expected:
        return True
    return hmac.compare_digest(request.headers.get("x-internal-token", ""), expected)


@app.get("/internal/health")
def health(request: Request):
    bundle = getattr(request.app.state, "bundle", None)
    return {"data": {
        "status": "ok",
        "mode": "mock" if mock_mode() else "model",
        "bundle_version": bundle.version if bundle else None,
    }}


@app.post("/internal/predict")
async def predict(request: Request):
    if not token_ok(request):
        return error(401, "unauthorized", "내부 토큰이 없거나 틀렸습니다")

    content_type = request.headers.get("content-type", "").split(";")[0].strip().lower()
    if content_type not in CSV_TYPES:
        return error(415, "unsupported_media_type", "Content-Type은 text/csv여야 합니다")

    body = await request.body()
    if len(body) > MAX_BYTES:
        return error(413, "payload_too_large", "CSV는 20MB 이하여야 합니다")
    if not body.strip():
        return error(400, "empty_body", "CSV가 비어 있습니다")

    bundle = getattr(request.app.state, "bundle", None)
    try:
        # 실제 추론은 번들이 쓰는 센서 열이 모두 있어야 한다
        info = check_csv(body, None if mock_mode() or bundle is None else bundle.features)
    except CsvError as e:
        return error(400, e.code, e.message)

    if mock_mode():
        scenario = request.headers.get("x-mock-scenario") or os.getenv("AI_MOCK_SCENARIO", "warning")
        return {"data": mock.build_result(info, scenario.strip().lower())}

    if bundle is None:
        return error(503, "bundle_not_loaded", "모델 번들이 적재되지 않았습니다")

    from app.pipeline import InputError, analyze
    try:
        result = await run_in_threadpool(analyze, body, bundle)
    except InputError as e:
        return error(400, e.code, e.message)
    except Exception:
        log.exception("추론 실패")
        return error(500, "internal_error", "분석 중 오류가 발생했습니다")
    return {"data": result}
