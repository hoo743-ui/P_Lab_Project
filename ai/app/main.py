from fastapi import FastAPI

app = FastAPI(title="P-Lab AI", docs_url="/internal/docs", openapi_url="/internal/openapi.json")


@app.get("/internal/health")
def health():
    return {"data": {"status": "ok"}}
