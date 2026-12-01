# P_Lab_Project

> [!IMPORTANT]
> **작업 전에 꼭 읽어주세요 → [협업 가이드 (CONTRIBUTING.md)](CONTRIBUTING.md)**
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
                             │                          │
                    RDS(MySQL) · Redis              모델 번들
```

| 구분 | 기술 | 역할 |
|---|---|---|
| 프론트엔드 | React (Nginx로 제공) | 화면 |
| 업무·인증 서버 | Spring Boot + Spring Security | 로그인, 권한, 업로드, 결과 저장·조회 |
| AI 서버 | FastAPI + PyTorch | CSV 검증, 이상 분석 |
| 업무 데이터 | AWS RDS(MySQL), Redis | 사용자, 설비, 분석 결과 |
| 파일 저장 | S3 | 업로드 파일, 모델 번들 |
| 학습 | 학과 GPU 서버 | 모델 학습, 번들 생성 |
| 배포 | AWS EC2 + Docker Compose | 서비스 운영 |

- 프론트엔드는 Spring Boot의 공개 API(`/api/...`)만 호출한다.
- FastAPI는 Spring Boot만 호출하는 내부 API(`/internal/...`)이며 외부에 노출하지 않는다.
- FastAPI는 DB에 연결하지 않고 외부 통신도 하지 않는다. 분석 결과 저장, S3 업로드, LLM 호출은 Spring Boot가 한다.

## 폴더

| 폴더 | 내용 | 담당 |
|---|---|---|
| `front/` | React 프론트엔드 | 프론트엔드 |
| `backend/` | Spring Boot 서버 ([실행 방법](backend/README.md)) | 백엔드 |
| `ai/` | FastAPI 서버, 학습·전처리 코드 | AI |
| `deploy/` | EC2용 compose, 배포 스크립트 | 공통 |
| `.github/workflows/` | CI 설정 | 공통 |

## 버전

### AI

| 항목 | 버전 | 근거 |
|---|---|---|
| Python | 3.9.21 | 학과 서버 실측. Docker 이미지와 CI도 같은 버전으로 고정. 공식 지원 종료 버전이나 서버 환경에 맞춤 |
| PyTorch | 2.1.2 (서빙은 CPU 빌드) | 학과 서버 실측 |
| NumPy | 1.26.2 | 학과 서버 실측 |
| FastAPI, pandas | 확인 후 고정 | 미확정 |

### 백엔드

| 항목 | 버전 |
|---|---|
| Java | 21 LTS |
| Spring Boot | 3.5.16 |
| Spring Security | 6.5.x |
| Spring Data JPA | 3.5.x |
| Hibernate | 6.6.x |
| Gradle | 8.14.3 |
| Embedded Tomcat | 10.1.x |
| AWS SDK for Java | 2.x |

Spring Security, JPA, Hibernate 등 세부 라이브러리 버전은 Spring Boot의 의존성 관리 기준을 따른다.

### 데이터베이스

| 항목 | 버전 |
|---|---|
| MySQL | 8.4 (배포: AWS RDS 8.4.11 · 로컬: Docker 8.4) |
| Redis | 7.4 |

### 프론트엔드

| 항목 | 버전 |
|---|---|
| Node | 20 |
| React | 19.2 |
| Vite | 7.2 |
| TypeScript | 5.9 |

### 인프라

| 항목 | 버전 |
|---|---|
| 서버 OS | Ubuntu 24.04 LTS |
| Docker Compose | 2.40.3 |
| Docker Engine | 29.1.3 |

확인되지 않은 버전은 임의로 확정하지 않는다.

## 로컬 개발

```
cp .env.example .env                  # 값 채우기
docker compose up -d                  # MySQL + Redis
docker compose --profile ai up -d     # + FastAPI
```

| 서비스 | 포트 | 공개 범위 |
|---|---|---|
| Spring Boot | 8080 | 같은 PC 안에서만 (`127.0.0.1`) |
| React 개발 서버 | 5173 (Vite 기본값) | 같은 PC 안에서만 |
| FastAPI | 8000 | 같은 PC 안에서만 (`127.0.0.1`) |
| MySQL | 3306 | 같은 PC 안에서만 |
| Redis | 6379 | 같은 PC 안에서만 |

로컬에서는 MySQL 컨테이너를 쓰고, 배포 서버만 RDS를 쓴다. 백엔드 실행 순서는 [backend/README.md](backend/README.md)를 본다.

배포 환경에서 FastAPI, Redis 포트는 외부에 열지 않는다. RDS는 EC2에서만 접속할 수 있다.

## 환경변수

값은 저장소에 올리지 않는다. 각자 `.env`에 넣는다.

| 이름 | 사용처 | 설명 |
|---|---|---|
| `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD` | MySQL, Spring Boot | DB 접속 |
| `MYSQL_ROOT_PASSWORD` | 로컬 compose | 로컬 MySQL 컨테이너의 관리자 암호 |
| `DB_HOST`, `DB_PORT` | 배포 서버 | RDS 주소와 포트 |
| `AI_SERVER_URL` | Spring Boot | FastAPI 주소 |
| `AI_SOURCE_DIR` | 로컬 compose | FastAPI 코드 경로 |
| `AI_BUNDLE_DIR` | compose | 모델 번들 폴더 경로 |
| `BUNDLE_DIR` | FastAPI | 컨테이너 안의 번들 위치 |
| `INTERNAL_TOKEN` | Spring Boot, FastAPI | 서버 간 인증. Spring이 `X-Internal-Token` 헤더로 보낸다 |
| `IMAGE_TAG`, `BUNDLE_S3_URI` | 배포 서버 | 배포할 이미지 태그, 번들 S3 위치 |

## API 공통 규칙

| 항목 | 규칙 |
|---|---|
| 공개 API 기본 경로 | `/api` |
| 내부 API 기본 경로 | `/internal` |
| 일반 요청 | `Content-Type: application/json` |
| 성공 응답 | `{ "data": ... }` |
| 오류 응답 | `{ "error": { "code": "not_found", "message": "..." } }` |
| 오류 코드 | 소문자 `snake_case` (`invalid_input`, `unauthorized`, `csrf_invalid`, `ai_unavailable` 등) |
| JSON 필드명 | `snake_case` |
| 날짜 | `YYYY-MM-DD` |
| 날짜·시각 | ISO 8601 UTC |
| 역할 | `USER`, `ADMIN` |
| 인증 | Spring Security 서버 세션 + CSRF 토큰 |
| 업로드 한도 | 20MB (Nginx, Spring, FastAPI 동일) |

### 인증 흐름

1. 프론트는 앱 시작 시 `GET /api/auth/csrf`를 호출한다. 응답과 함께 쿠키 `XSRF-TOKEN`이 내려온다.
2. POST, PUT, PATCH, DELETE 요청에는 그 값을 헤더 `X-XSRF-TOKEN`으로 보낸다. 없으면 403 `csrf_invalid`.
3. 로그인하면 세션 쿠키가 생긴다. 로그인이 필요한 API를 세션 없이 부르면 401 `unauthorized`.
4. `/api/admin/**`은 `ADMIN`만 호출할 수 있다.

### AI 내부 API

Spring Boot만 호출한다. 요청 헤더 `X-Internal-Token`이 필요하다.

| Method | URL | 요청 | 설명 |
|---|---|---|---|
| GET | `/internal/health` | 없음 | 동작 확인. `{ "data": { "status": "ok" } }` |
| POST | `/internal/predict` | `text/csv` (하루치, 20MB 이하) | 이상