# P_Lab_Project

> [!IMPORTANT]
> **처음이면 → [온보딩 안내 (docs/ONBOARDING.md)](docs/ONBOARDING.md)** · 작업 규칙 → [CONTRIBUTING.md](CONTRIBUTING.md)
>
> 1. `main`, `develop`에는 직접 push할 수 없습니다. 모든 변경은 PR로 올립니다.
> 2. `develop`에서 작업 브랜치를 만듭니다. (`feat/기능명`, `fix/버그명`)
> 3. PR의 base는 `develop`입니다. (기본 브랜치라 자동으로 잡힙니다. 배포용 `develop → main`만 base를 `main`으로 고릅니다)
> 4. CI 5개(`ai`, `backend`, `front`, `secrets-check`, `ownership`)가 통과해야 병합됩니다.
> 5. `.env`, 키 파일, 암호, 데이터, 모델 파일은 올리지 않습니다. 이 저장소는 공개 저장소입니다.
> 6. AI 코딩 도구(Claude Code, Cursor 등)를 쓰면 [AGENTS.md](AGENTS.md) 규칙을 따릅니다. 담당 영역 밖의 파일은 담당자 승인 없이 병합되지 않습니다.

설비 센서 데이터(CSV)를 올리면 AI가 하루 단위로 이상 여부, 이상 구간, 원인 센서를 알려주는 웹 서비스.

## 구성

```
사용자 → Nginx(React) → Spring Boot ──(내부 HTTP)──→ FastAPI
                          │     │                      │
                    RDS(MySQL)  Redis(세션)          모델 번들 ← S3
                          │
                          S3(업로드 파일)
```

| 구분 | 기술 | 역할 |
|---|---|---|
| 프론트엔드 | React (Nginx로 제공) | 화면 |
| 업무·인증 서버 | Spring Boot + Spring Security | 로그인, 권한, 업로드, 결과 저장·조회, API 문서 |
| AI 서버 | FastAPI + PyTorch | CSV 검증, 이상 분석 |
| 업무 데이터 | AWS RDS(MySQL) | 사용자, 설비, 분석 결과. 테이블은 Flyway가 자동 적용 |
| 세션 | Redis | 로그인 세션 (배포·재시작해도 유지) |
| 파일 저장 | S3 | 업로드 파일, 모델 번들 |
| 학습 | 학과 GPU 서버 | 모델 학습, 번들 생성 |
| 배포 | AWS EC2 + Docker Compose | 서비스 운영. 이미지는 GHCR |

- 프론트엔드는 Spring Boot의 공개 API(`/api/...`)만 호출한다.
- FastAPI는 Spring Boot만 호출하는 내부 API(`/internal/...`)이며 외부에 노출하지 않는다.
- FastAPI는 DB에 연결하지 않고 외부 통신도 하지 않는다. 분석 결과 저장, S3 업로드, LLM 호출은 Spring Boot가 한다.

## 폴더

| 폴더 | 내용 | 담당 |
|---|---|---|
| `front/` | React 프론트엔드 ([실행 방법](front/README.md)) | 프론트엔드 |
| `backend/` | Spring Boot 서버 ([실행 방법](backend/README.md)) | 백엔드 A·B |
| `ai/` | FastAPI 서버, 학습·전처리 코드 ([설명](ai/README.md)) | AI |
| `deploy/` | EC2용 compose, 배포 스크립트 | 인프라 |
| `docs/` | 온보딩 등 문서 | 누구나 |
| `.github/` | CI, 담당 영역(`owners.json`), CODEOWNERS | 인프라 |

## 버전

### AI

| 항목 | 버전 | 근거 |
|---|---|---|
| Python | 3.9.21 | 학과 서버 실측. Docker 이미지와 CI도 같은 버전. 공식 지원 종료 버전이나 서버 환경에 맞춤 |
| PyTorch | 2.1.2 (서빙은 CPU 빌드) | 학과 서버 실측 |
| NumPy | 1.26.2 | 학과 서버 실측 |
| pandas | 2.1.4 | NumPy 1.26과 호환 |
| FastAPI / uvicorn / pydantic | 0.110.1 / 0.29.0 / 2.6.4 | Python 3.9 지원 |

### 백엔드

| 항목 | 버전 |
|---|---|
| Java | 21 LTS |
| Spring Boot | 3.5.16 (Security 6.5, Data JPA 3.5, Hibernate 6.6, Tomcat 10.1) |
| Gradle | 8.14.3 |
| Flyway | Spring Boot 관리 버전 |
| Spring Session (Redis) | Spring Boot 관리 버전 |
| springdoc-openapi | 2.9.0 |
| AWS SDK for Java | 2.44.9 (BOM) |

세부 라이브러리 버전은 Spring Boot의 의존성 관리 기준을 따른다. 버전을 직접 적는 건 Boot가 관리하지 않는 것(springdoc, AWS SDK)뿐이다.

### 데이터베이스

| 항목 | 버전 |
|---|---|
| MySQL | 8.4 (배포: AWS RDS 8.4.11 · 로컬: Docker 8.4 · CI: Docker 8.4), `utf8mb4_unicode_ci`, UTC |
| Redis | 7.4 |

### 프론트엔드

| 항목 | 버전 |
|---|---|
| Node | 20 (20.19 이상) |
| React | 19.2 |
| Vite | 7.2 |
| TypeScript | 5.9 |

### 인프라

| 항목 | 버전 |
|---|---|
| 서버 OS | Ubuntu 24.04 LTS |
| CI 실행 환경 | `ubuntu-24.04` 고정 (26.04에는 Python 3.9 빌드가 없음) |
| Docker Compose | 2.40.3 |
| Docker Engine | 29.1.3 |

확인되지 않은 버전은 임의로 확정하지 않는다.

## 로컬 개발

```bash
cp .env.example .env                  # 로컬용 기본값이 들어 있어 그대로 쓴다 (PowerShell: Copy-Item .env.example .env)
docker compose up -d                  # MySQL + Redis
docker compose --profile ai up -d     # + FastAPI (기본은 가짜 결과 모드 AI_MOCK=1)
```

| 서비스 | 주소 | 공개 범위 |
|---|---|---|
| Spring Boot | `http://127.0.0.1:8080` | 같은 PC 안에서만 |
| API 문서 | `http://127.0.0.1:8080/swagger-ui/index.html` | 같은 PC 안에서만 |
| React 개발 서버 | `http://127.0.0.1:5173` | 같은 PC 안에서만 |
| FastAPI | `http://127.0.0.1:8000/internal/docs` | 같은 PC 안에서만 |
| MySQL | `127.0.0.1:3306` | 같은 PC 안에서만 |
| Redis | `127.0.0.1:6379` | 같은 PC 안에서만 |

로컬에서는 MySQL 컨테이너를 쓰고, 배포 서버만 RDS를 쓴다. 테이블은 백엔드가 뜰 때 Flyway가 양쪽에 똑같이 만든다. 백엔드 실행 순서는 [backend/README.md](backend/README.md)를 본다.

연결 확인: `GET /api/health/deps` → DB, Redis, AI 상태가 각각 나온다.

## 배포

```
작업 브랜치 → PR(squash) → develop → PR(merge commit) → main
                                                    └→ CI publish: GHCR 이미지 3개
EC2: cd ~/P_Lab_Project/deploy && ./deploy.sh   (번들 받기 → 이미지 pull → 재시작)
```

- 배포 환경에서 밖으로 열린 포트는 Nginx 80 하나다. FastAPI, Redis는 내부망(`internal`)에만 있다. RDS는 EC2 보안 그룹에서만 접속된다.
- 문제가 생기면 EC2 `deploy/.env`의 `IMAGE_TAG`를 이전 `sha-xxxxxxx` 태그로 바꾸고 `./deploy.sh`를 다시 실행한다.
- EC2는 끄지 않는다. 껐다 켜면 공인 IP가 바뀐다.

## 환경변수

값은 저장소에 올리지 않는다. 로컬은 `.env`(`.env.example` 복사), 배포는 EC2의 `deploy/.env`(`deploy/.env.example` 참고).

| 이름 | 사용처 | 설명 |
|---|---|---|
| `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD` | MySQL, Spring Boot | DB 접속 |
| `MYSQL_ROOT_PASSWORD` | 로컬 compose | 로컬 MySQL 관리자 암호 |
| `DB_HOST`, `DB_PORT` | 배포 | RDS 주소와 포트 |
| `JPA_DDL_AUTO` | Spring Boot | 기본 `validate`. 바꾸지 않는다 |
| `AI_SERVER_URL` | Spring Boot | FastAPI 주소 |
| `INTERNAL_TOKEN` | Spring Boot, FastAPI | 서버 간 인증 (`X-Internal-Token`). 로컬은 비워도 된다 |
| `S3_BUCKET`, `AWS_REGION` | Spring Boot | 업로드 파일 버킷. 키는 쓰지 않는다 (EC2 IAM 역할) |
| `API_DOCS_ENABLED` | Spring Boot | `/swagger-ui` 노출 여부 (기본 `true`) |
| `AI_MOCK`, `AI_MOCK_SCENARIO` | FastAPI | `1`이면 가짜 결과. 시나리오 normal / warning / danger / unanalyzed |
| `AI_BUNDLE_DIR`, `BUNDLE_VERSION` | compose, FastAPI | 모델 번들 폴더와 버전 |
| `AI_SOURCE_DIR` | 로컬 compose | FastAPI 코드 경로 |
| `IMAGE_TAG`, `BUNDLE_S3_URI` | 배포 | 배포할 이미지 태그, 번들 S3 위치 |

## API 공통 규칙

| 항목 | 규칙 |
|---|---|
| 공개 API 기본 경로 | `/api` |
| 내부 API 기본 경로 | `/internal` |
| API 문서 | `/swagger-ui/index.html` (백엔드 코드에서 자동 생성) |
| 일반 요청 | `Content-Type: application/json` |
| 성공 응답 | `{ "data": ... }` |
| 오류 응답 | `{ "error": { "code": "not_found", "message": "..." } }` |
| 오류 코드 | 소문자 `snake_case`, 도메인 단어로 시작 (`user_email_duplicated`, `csrf_invalid`, `ai_unavailable` 등) |
| JSON 필드명 | `snake_case` |
| 날짜 | `YYYY-MM-DD` |
| 날짜·시각 | ISO 8601 UTC |
| 역할 | `USER`, `ADMIN` |
| 인증 | 서버 세션(Redis 저장, 쿠키 `SESSION`) + CSRF 토큰 |
| 업로드 한도 | 20MB (Nginx, Spring, FastAPI 동일) |

### 인증 흐름

1. 프론트는 앱 시작 시 `GET /api/auth/csrf`를 호출한다. 응답과 함께 쿠키 `XSRF-TOKEN`이 내려온다.
2. POST, PUT, PATCH, DELETE 요청에는 그 값을 헤더 `X-XSRF-TOKEN`으로 보낸다. 없으면 403 `csrf_invalid`.
3. 로그인하면 세션 쿠키(`SESSION`)가 생긴다. 로그인이 필요한 API를 세션 없이 부르면 401 `unauthorized`.
4. `/api/admin/**`은 `ADMIN`만 호출할 수 있다.

프론트는 `front/src/api/client.ts`가 1~3을 자동으로 처리한다.

### 로그인 없이 열리는 API

| URL | 설명 |
|---|---|
| `GET /api/health` | 서버 동작 확인 |
| `GET /api/health/deps` | DB, Redis, AI 연결 상태 |
| `GET /api/auth/csrf` | CSRF 토큰 발급 |
| `POST /api/auth/signup`, `POST /api/auth/login` | 회원가입, 로그인 (백엔드 A 구현 예정) |
| `/swagger-ui/**`, `/v3/api-docs/**` | API 문서 |

### AI 내부 API

Spring Boot만 호출한다 (`AiClient`). 요청 헤더 `X-Internal-Token`이 필요하다.

| Method | URL | 요청 | 설명 |
|---|---|---|---|
| GET | `/internal/health` | 없음 | 동작 확인. 모드(`mock`/`model`)와 번들 버전 |
| POST | `/internal/predict` | `text/csv` (하루치, 20MB 이하) | 이상 여부, 등급(NORMAL/WARNING/DANGER), 건강 지수, 이상 구간, 원인 센서 |

응답 형식은 [ai/README.md](ai/README.md)와 백엔드 `AiPredictResult`를 본다.
