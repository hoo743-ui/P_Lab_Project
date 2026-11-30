# P_Lab_Project

> [!IMPORTANT]
> **작업 전에 꼭 읽어주세요 → [협업 가이드 (CONTRIBUTING.md)](CONTRIBUTING.md)**
>
> 1. `main`, `develop`에는 직접 push할 수 없습니다. 모든 변경은 PR로 올립니다.
> 2. `develop`에서 작업 브랜치를 만듭니다. (`feat/기능명`, `fix/버그명`)
> 3. PR의 base는 `develop`으로 바꿉니다. 기본값이 `main`으로 잡힙니다.
> 4. CI 4개(`ai`, `backend`, `front`, `secrets-check`)가 통과해야 병합됩니다.
> 5. `.env`, 키 파일, 암호, 데이터, 모델 파일은 올리지 않습니다. 이 저장소는 공개 저장소입니다.

설비 센서 데이터(CSV)를 올리면 AI가 하루 단위로 이상 여부, 이상 구간, 원인 센서를 알려주는 웹 서비스.

## 구성

```
사용자 → Nginx(React) → Spring Boot ──(내부 HTTP)──→ FastAPI
                             │                          │
                       MySQL · Redis                모델 번들
```

| 구분 | 기술 | 역할 |
|---|---|---|
| 프론트엔드 | React (Nginx로 제공) | 화면 |
| 업무·인증 서버 | Spring Boot + Spring Security | 로그인, 권한, 업로드, 결과 저장·조회 |
| AI 서버 | FastAPI + PyTorch | CSV 검증, 이상 분석 |
| 업무 데이터 | MySQL, Redis | 사용자, 설비, 분석 결과 |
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
| `backend/` | Spring Boot 서버 | 백엔드 |
| `ai/` | FastAPI 서버, 학습·전처리 코드 | AI |
| `deploy/` | EC2용 compose, 배포 스크립트 | 공통 |
| `.github/workflows/` | CI 설정 | 공통 |

## 버전

### AI

| 항목 | 버전 | 근거 |
|---|---|---|
| Python | 3.9 | 학과 서버 실측. 공식 지원 종료 버전이나 서버 환경에 맞춤 |
| PyTorch | 2.1.2 (서빙은 CPU 빌드) | 학과 서버 실측 |
| NumPy | 1.26.2 | 학과 서버 실측 |
| FastAPI, pandas | 확인 후 고정 | 미확정 |

### 백엔드

| 항목 | 버전 |
|---|---|
| Java | 21 LTS |
| Spring Boot | 3.5.x |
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
| MySQL | 8.4 |
| Redis | 7.4 |

### 프론트엔드

| 항목 | 버전 |
|---|---|
| Node, React | 확인 후 기재 |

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
| FastAPI | 8000 | 같은 PC 안에서만 (`127.0.0.1`) |
| MySQL | 3306 | 같은 PC 안에서만 |
| Redis | 6379 | 같은 PC 안에서만 |
| Spring Boot | 확인 후 기재 | |
| React 개발 서버 | 확인 후 기재 | |

배포 환경에서 FastAPI, MySQL, Redis 포트는 외부에 열지 않는다.

## 환경변수

값은 저장소에 올리지 않는다. 각자 `.env`에 넣는다.

| 이름 | 사용처 | 설명 |
|---|---|---|
| `MYSQL_ROOT_PASSWORD`, `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD` | MySQL, Spring Boot | DB 접속 |
| `AI_SERVER_URL` | Spring Boot | FastAPI 주소 |
| `AI_SOURCE_DIR` | 로컬 compose | FastAPI 코드 경로 |
| `AI_BUNDLE_DIR` | compose | 모델 번들 폴더 경로 |
| `BUNDLE_DIR` | FastAPI | 컨테이너 안의 번들 위치 |
| `INTERNAL_TOKEN` | Spring Boot, FastAPI | 서버 간 인증 (사용 여부 미정) |
| `IMAGE_TAG`, `BUNDLE_S3_URI` | 배포 서버 | 배포할 이미지 태그, 번들 S3 위치 |

## API 공통 규칙

| 항목 | 규칙 |
|---|---|
| 공개 API 기본 경로 | `/api` |
| 내부 API 기본 경로 | `/internal` |
| 일반 요청 | `Content-Type: application/json` |
| 성공 응답 | `{ "data": ... }` |
| 오류 응답 | `{ "error": ... }` |
| JSON 필드명 | `snake_case` |
| 날짜 | `YYYY-MM-DD` |
| 날짜·시각 | ISO 8601 UTC |
| 역할 | `USER`, `ADMIN` |
| 인증 | Spring Security 서버 세션 (제안) |

### AI 내부 API

| Method | URL | 설명 |
|---|---|---|
| GET | `/internal/health` | 서버 동작과 모델 번들 적재 여부 |
| GET | `/internal/version` | 모델 버전, 임계값, 필수 컬럼 |
| POST | `/internal/validate` | CSV 형식 검증 (제안) |
| POST | `/internal/predict` | 설비 1대의 하루치 CSV 분석 |

## 브랜치와 작업 흐름

| 브랜치 | 용도 |
|---|---|
| `main` | 발표·배포 기준 |
| `develop` | 개발 통합 |
| 작업 브랜치 | `develop`에서 분기해 PR로 병합 |

1. `develop`에서 작업 브랜치를 만든다. (`feat/...`, `fix/...`, `chore/...`)
2. 작업하고 푸시한다.
3. `develop`으로 PR을 연다.
4. CI가 통과하고 팀원이 승인하면 Squash merge로 병합한다.
5. 발표·배포 시점에 `develop`에서 `main`으로 PR을 열고 Merge commit으로 병합한다.

`main`, `develop`에는 직접 푸시하지 않는다.

## CI/CD

PR과 푸시마다 GitHub Actions가 아래를 자동으로 검사한다.

| 작업 | 내용 |
|---|---|
| `ai` | Python 3.9 환경에서 문법 검사, 테스트 |
| `backend` | Gradle 빌드와 테스트 |
| `front` | npm 설치와 빌드 |
| `secrets-check` | 올리면 안 되는 파일이 포함됐는지 검사 |
| `publish` | `main` 병합 시 Docker 이미지를 빌드해 GHCR에 올림 |

해당 폴더에 코드가 없으면 그 작업은 건너뛴다.

배포는 EC2에서 `deploy/deploy.sh`를 실행한다. 모델 번들을 S3에서 받고, GHCR에서 이미지를 받아 컨테이너를 다시 띄운다.

| 이미지 | 내용 |
|---|---|
| `ghcr.io/hoo743-ui/p_lab_project-front` | Nginx + React 빌드 결과 |
| `ghcr.io/hoo743-ui/p_lab_project-backend` | Spring Boot |
| `ghcr.io/hoo743-ui/p_lab_project-ai` | FastAPI |

## 저장소에 올리지 않는 것

이 저장소는 공개 저장소다.

- 비밀값: `.env`, 비밀번호, 키 파일(`.pem`), 토큰
- 접속 정보: 서버 주소, 계정 이름, 클라우드 계정 번호, 버킷 이름
- 데이터: 원본 CSV, 가공 데이터(`.npy`)
- 모델: 가중치(`.pt`), 번들(`.tar.gz`)

실수로 올렸다면 파일을 지우는 것만으로는 부족하다. 커밋 기록에 남으므로 해당 비밀값을 즉시 바꾼다.
