# backend

Spring Boot 서버. 로그인·권한, 업로드, 분석 결과 저장·조회, AI 서버 호출을 맡는다.

| 항목 | 값 |
|---|---|
| Java | 21 |
| Spring Boot | 3.5.16 |
| Gradle | 8.14.3 (Wrapper) |
| 포트 | 8080 |
| 기본 패키지 | `com.plab.backend` |

## 로컬 실행

1. `java -version`으로 21이 나오는지 확인한다.
2. 레포 루트에서 `.env.example`을 `.env`로 복사한다. 로컬용 기본값이 들어 있어 **그대로 써도 된다**. `.env`는 커밋하지 않는다.
3. 루트에서 `docker compose up -d`로 MySQL, Redis를 띄운다. `docker compose ps`에서 둘 다 `healthy`가 되면 준비된 것이다. 테이블은 5번에서 서버가 뜰 때 Flyway가 자동으로 만든다.
4. `.env` 값을 환경변수로 넣는다. 터미널을 새로 열 때마다 해야 한다.

   PowerShell (루트 폴더에서):
   ```powershell
   Get-Content .env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
       $k, $v = $_ -split '=', 2
       [Environment]::SetEnvironmentVariable($k.Trim(), $v.Trim(), 'Process')
   }
   ```
   Git Bash / Mac:
   ```bash
   set -a; source .env; set +a
   ```
   IntelliJ를 쓰면 Run 설정의 Environment variables에 넣어도 된다.

5. 같은 터미널에서 실행한다.
   ```bash
   cd backend
   ./gradlew bootRun      # Windows: .\gradlew.bat bootRun
   ```
6. 확인: `http://127.0.0.1:8080/api/health` → `{"data":{"status":"ok"}}`, API 문서는 `http://127.0.0.1:8080/swagger-ui/index.html`
7. AI 서버가 필요하면 루트에서 `docker compose --profile ai up -d`를 실행한다.

## 자주 막히는 것

| 증상 | 해결 |
|---|---|
| `Communications link failure` | MySQL이 안 떠 있다. `docker compose ps` 확인 |
| 로그인이 안 되거나 `RedisConnectionFailure` | Redis가 안 떠 있다. 세션이 Redis에 저장된다. `docker compose up -d` |
| `Access denied for user` | 4번 환경변수가 안 들어갔다. 같은 터미널에서 실행했는지 확인 |
| `Schema-validation: missing table` | 엔티티에 맞는 SQL 파일이 `db/migration`에 없다 |
| `Validate failed: Migration checksum mismatch` | 이미 적용된 SQL 파일을 고쳤다. 머지 전이면 `docker compose down -v` 후 다시 띄우고, 머지 후면 원래대로 되돌리고 새 파일을 추가한다 |
| POST가 403 `csrf_invalid` | CSRF 토큰이 없다. `GET /api/auth/csrf` 후 `X-XSRF-TOKEN` 헤더로 보낸다 |
| 다른 API가 401 `unauthorized` | 로그인 세션이 없다 |
| 포트 8080 사용 중 | 이미 켜진 서버를 끈다 |

## 테스트

```bash
./gradlew build
```

H2 메모리 DB로 돌아서 MySQL 없이 된다. CI는 여기에 더해 MySQL 8.4를 띄워서 `db/migration`의 SQL이 실제로 적용되고 엔티티와 맞는지(`MigrationMySqlTest`)까지 검사한다.

## 패키지 구조

```text
com.plab.backend
├── global/        # 공용. 고칠 때는 따로 작은 PR로
│   ├── config/      SecurityConfig, JpaConfig(시각 자동 기록), S3Config(S3Client), OpenApiConfig(API 문서)
│   ├── entity/      BaseTimeEntity (created_at, updated_at) — 모든 엔티티가 상속
│   ├── security/    CSRF 토큰 API, 보안 오류 응답
│   ├── exception/   ErrorCode(인터페이스), CommonErrorCode, BusinessException, 전역 예외 처리
│   ├── response/    ApiResponse, ErrorResponse
│   └── client/      AiClient (FastAPI 호출)
├── health/        # 동작 확인용
├── user/          # A: 회원, 로그인
├── equipment/     # A: 설비
├── judgment/      # A: 판정
├── inspection/    # A: 점검
├── upload/        # B: CSV 업로드
├── analysis/      # B: 분석 요청·결과
└── dashboard/     # B: 대시보드
```

담당과 규칙은 루트 `CONTRIBUTING.md`의 "백엔드 규칙"을 본다.
```text
src/main/resources/
├── application.yml          # 공용 설정 (값은 환경변수)
└── db/migration/            # Flyway SQL. 패키지별 폴더 (README 참고)
    ├── user/  equipment/  judgment/  inspection/     # A
    └── upload/  analysis/  dashboard/                # B
```

## 공용 기능 쓰는 법

| 필요한 것 | 쓰는 법 |
|---|---|
| 테이블 | `db/migration/<패키지>/V{yyyyMMdd}_{HHmm}__{설명}.sql` 추가 → 서버 시작 시 자동 적용 |
| 엔티티 | `public class User extends BaseTimeEntity` (SQL에 `created_at`, `updated_at` 컬럼) |
| 응답 | `ApiResponse.of(data)` / 오류는 `throw new BusinessException(XxxErrorCode.YYY)` |
| 로그인 사용자 | 세션(Redis). 로그인 API에서 `securityContextRepository.saveContext(...)` |
| 파일 저장 | `S3Client` 주입, 버킷은 `@Value("${storage.s3.bucket}")` |
| AI 분석 | `AiClient.predict(csvBytes)` → `AiPredictResult` |
| API 문서 | 컨트롤러 `@Tag(name = "user")`, 메서드 `@Operation(summary = "회원가입")` |
