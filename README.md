# P_Lab_Project

# P_Lab_Project

설비 센서 데이터(CSV)를 올리면 AI가 하루 단위로 이상 여부, 이상 구간, 원인 센서를 알려주는 웹 서비스.

## 구성

```
사용자 → React → Spring Boot ──(내부 HTTP)──→ FastAPI
                     │                           │
                   MySQL                     모델 번들
```

| 구분 | 기술 | 역할 |
|---|---|---|
| 프론트엔드 | React | 화면 |
| 업무·인증 서버 | Spring Boot + Spring Security | 로그인, 권한, 업로드, 결과 저장·조회 |
| AI 서버 | FastAPI + PyTorch | CSV 검증, 이상 분석 |
| 업무 데이터 | MySQL | 사용자, 설비, 분석 결과 |
| 파일 저장 | S3 | 업로드 파일, 모델 번들 |
| 학습 | 학과 GPU 서버 | 모델 학습, 번들 생성 |
| 배포 | AWS EC2 + Docker Compose | 서비스 운영 |

- 프론트엔드는 Spring Boot의 공개 API(`/api/...`)만 호출한다.
- FastAPI는 Spring Boot만 호출하는 내부 API(`/internal/...`)이며 외부에 노출하지 않는다.
- FastAPI는 DB에 연결하지 않는다. 분석 결과는 Spring Boot가 저장한다.

## 폴더

| 폴더 | 내용 | 담당 |
|---|---|---|
| `front/` | React 프론트엔드 | 프론트엔드 |
| `backend/` | Spring Boot 서버 | 백엔드 |
| `ai/` | FastAPI 서버, 학습·전처리 코드 | AI |

## 버전

| 영역 | 항목 | 버전 | 근거 |
|---|---|---|---|
| AI | Python | 3.9 | 학과 서버 실측 |
| AI | PyTorch | 2.1.2 (서빙은 CPU 빌드) | 학과 서버 실측 |
| AI | NumPy | 1.26.2 | 학과 서버 실측 |
| AI | FastAPI, pandas | 확인 후 고정 | 미확정 |
| DB | MySQL | 8.4 | 로컬 compose |
| 캐시 | Redis | 7.4 | 로컬 compose |
| 백엔드 | Java, Spring Boot, Gradle | 확인 후 기재 | 미확정 |
| 프론트엔드 | Node, React | 확인 후 기재 | 미확정 |

확인되지 않은 버전은 임의로 확정하지 않는다.

## 포트 (로컬 개발)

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
| `AI_SOURCE_DIR` | compose | FastAPI 코드 경로 |
| `AI_BUNDLE_DIR` | compose | 모델 번들 폴더 경로 |
| `BUNDLE_DIR` | FastAPI | 컨테이너 안의 번들 위치 |
| `INTERNAL_TOKEN` | Spring Boot, FastAPI | 서버 간 인증 (사용 여부 미정) |

## API 공통 규칙

| 항목 | 규칙 |
|---|---|
| 공개 API 기본 경로 | `/api` |
| 내부 API 기본 경로 | `/internal` |
| 성공 응답 | `{ "data": ... }` |
| 오류 응답 | `{ "error": ... }` |
| JSON 필드명 | `snake_case` |
| 날짜·시각 | ISO 8601 UTC |
| 역할 | `USER`, `ADMIN` |

## 브랜치

| 브랜치 | 용도 |
|---|---|
| `main` | 발표·배포 기준 |
| `develop` | 개발 통합 |
| 작업 브랜치 | `develop`에서 분기해 PR로 병합 |

## 저장소에 올리지 않는 것

- 비밀값: `.env`, 비밀번호, 키 파일(`.pem`), 토큰
- 접속 정보: 서버 주소, 계정 이름, 클라우드 계정 번호, 버킷 이름
- 데이터: 원본 CSV, 가공 데이터(`.npy`)
- 모델: 가중치(`.pt`), 번들(`.tar.gz`)

실수로 올렸다면 파일을 지우는 것만으로는 부족하다. 커밋 기록에 남으므로 해당 비밀값을 즉시 바꾼다.
