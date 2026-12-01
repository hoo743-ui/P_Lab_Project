# 온보딩 안내

처음 합류한 사람이 **세팅 → 실행 확인 → 첫 PR**까지 한 번에 따라 할 수 있게 정리한 문서다.
규칙의 근거와 세부 내용은 [CONTRIBUTING.md](../CONTRIBUTING.md), 전체 구조와 버전은 [README](../README.md)를 본다.

---

## 0. 합류 체크리스트

| # | 할 일 | 확인 |
|---|---|---|
| 1 | GitHub 아이디를 관리자(@hoo743-ui)에게 전달 | ☐ |
| 2 | 저장소 초대 수락 | ☐ |
| 3 | 관리자가 `.github/owners.json`에 내 담당 영역 등록 (이게 없으면 내 PR의 `ownership` 검사가 실패한다) | ☐ |
| 4 | 팀 노션에서 비공개 정보 확인 (서버 주소, RDS 계정 등. 저장소에는 절대 없다) | ☐ |
| 5 | 아래 1~4장을 따라 로컬 실행 확인 | ☐ |
| 6 | 5장 연습 PR 하나 병합 | ☐ |

## 1. 담당과 내 작업 위치

| 담당 | 내가 고치는 곳 | 같이 보는 문서 |
|---|---|---|
| 프론트 | `front/` | [front/README.md](../front/README.md) |
| 백엔드 A | `backend/.../user, equipment, judgment, inspection/` + `db/migration/` 같은 이름 폴더 | [backend/README.md](../backend/README.md) |
| 백엔드 B | `backend/.../upload, analysis, dashboard/` + `db/migration/` 같은 이름 폴더 | [backend/README.md](../backend/README.md) |
| AI | `ai/` | [ai/README.md](../ai/README.md) |

- 내 영역 밖 파일을 고쳐야 하면 **먼저 담당자에게 말한다.** PR에 섞이면 `ownership` 검사가 실패하고 그 담당자의 Approve가 있어야 통과한다.
- 백엔드 공용(`global/`, `application.yml`, `build.gradle`)은 기능 PR에 섞지 않고 따로 작은 PR로 올린다. 필요한 공용 기능(세션, S3, API 문서, 시각 자동 기록, 테이블 자동 적용)은 이미 들어가 있어서 고칠 일이 거의 없다.

## 2. 설치

| 도구 | 누가 | 확인 명령 |
|---|---|---|
| Git | 전원 | `git --version` |
| Docker Desktop | 전원 | `docker --version` (Docker Desktop이 **켜져 있어야** 한다) |
| JDK 21 | 백엔드 | `java -version` → 21 |
| Node 20.19 이상 | 프론트 | `node -v` |
| Python 3.9 | AI (선택) | 로컬 테스트용. 서버 실행은 Docker로 한다 |
| VS Code 또는 IntelliJ | 전원 | |

Windows는 PowerShell 기준이다. 경로에 한글·공백이 있으면 `"..."`로 감싼다.

## 3. 처음 한 번: 받기와 로컬 서비스 띄우기

```powershell
git clone https://github.com/hoo743-ui/P_Lab_Project.git
cd P_Lab_Project
git checkout develop
Copy-Item .env.example .env          # Mac/Git Bash: cp .env.example .env
docker compose up -d                 # MySQL 8.4 + Redis 7.4
docker compose ps                    # mysql, redis 둘 다 (healthy) 가 될 때까지 기다린다
```

`.env.example`에 로컬용 기본값이 들어 있어서 **`.env`는 고치지 않아도 된다.** `.env`는 git에 올라가지 않는다.

AI 서버까지 필요하면(백엔드 B, 통합 테스트):

```powershell
docker compose --profile ai up -d    # 기본은 가짜 결과 모드(AI_MOCK=1). 모델 파일 필요 없음
```

## 4. 실행 확인 (담당별)

### 백엔드

```powershell
# 루트에서: .env 값을 현재 터미널 환경변수로 넣기 (터미널 새로 열 때마다)
Get-Content .env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2
    [Environment]::SetEnvironmentVariable($k.Trim(), $v.Trim(), 'Process')
}
cd backend
.\gradlew.bat bootRun
```

| 열어볼 주소 | 기대 결과 |
|---|---|
| `http://127.0.0.1:8080/api/health` | `{"data":{"status":"ok"}}` |
| `http://127.0.0.1:8080/api/health/deps` | `db: ok`, `redis: ok`, `ai: ok`(AI를 띄웠으면) |
| `http://127.0.0.1:8080/swagger-ui/index.html` | API 문서 화면 |

테스트: `.\gradlew.bat build` (MySQL·Redis 없이 돈다. CI와 같은 명령)

### 프론트

```powershell
cd front
npm ci
npm run dev       # http://127.0.0.1:5173
```

`/api` 요청은 자동으로 로컬 백엔드(8080)로 넘어간다. 백엔드를 안 띄웠으면 화면의 연결 상태가 실패로 나오는 게 정상이다.

### AI

```powershell
docker compose --profile ai up -d
# http://127.0.0.1:8000/internal/docs
cd ai
pip install -r requirements.txt pytest httpx
pytest tests -q
```

## 5. 첫 PR 연습 (10분)

실제 흐름을 한 번 그대로 해본다. 자기 담당 폴더의 README에 한 줄을 추가하는 정도면 충분하다.

```powershell
git checkout develop
git pull
git checkout -b docs/hello-<내아이디>
# 파일 수정
git status                                   # 올라갈 파일 확인 (.env, 데이터 없는지)
git add -A
git commit -m "docs(front): 온보딩 확인"       # 종류(영역): 내용
git push -u origin docs/hello-<내아이디>
```

1. GitHub에 뜨는 **Compare & pull request**를 누른다. base가 `develop`인지 본다.
2. PR 제목도 커밋 형식으로 쓴다. (squash라 PR 제목이 최종 커밋 메시지가 된다)
3. CI 5개(`ai`, `backend`, `front`, `secrets-check`, `ownership`)가 초록이 될 때까지 기다린다.
4. **Squash and merge**. 브랜치는 자동으로 지워진다.
5. 로컬 정리: `git checkout develop; git pull`

## 6. 매일 작업 흐름

```
develop 최신화 → 작업 브랜치 → 작업·커밋 → push → PR → CI 초록 → Squash merge
```

```powershell
git checkout develop; git pull
git checkout -b feat/<기능>
# ... 작업 ...
git fetch origin; git merge origin/develop   # PR 전에, 또는 "out-of-date"가 뜨면
git push -u origin feat/<기능>
```

- PR 하나에 한 가지 작업. 브랜치는 1~2일 안에 병합한다. 오래 둘수록 충돌이 커진다.
- 충돌이 나면 혼자 한쪽을 골라 덮지 말고 상대와 같이 본다.
- API 형식을 바꾸면 PR 본문에 전·후를 적고 상대 파트에 알린다.

## 7. 백엔드가 알아야 할 것

### 테이블 만들기 (Flyway)

```
backend/src/main/resources/db/migration/user/V20261203_1430__create_user.sql
```

1. SQL 파일을 **자기 패키지 폴더**에 추가한다. 이름의 날짜·시간은 파일을 만든 시각이다.
2. 엔티티를 만들고 `BaseTimeEntity`를 상속한다. SQL에 `created_at`, `updated_at` 컬럼을 넣는다.
3. `bootRun` → Flyway가 로컬 MySQL에 적용 → Hibernate가 엔티티와 테이블이 맞는지 검사(`validate`).
4. 같은 PR로 올린다. CI가 MySQL 8.4에서 한 번 더 검사한다. 배포하면 RDS에도 자동 적용된다.

> **develop에 머지된 SQL 파일은 절대 고치지 않는다.** 바꿀 게 있으면 새 파일에 `ALTER TABLE`을 쓴다.
> 머지 전 내 SQL을 고쳤다가 checksum 오류가 나면 로컬 DB를 비운다: `docker compose down -v; docker compose up -d`

### 코드 패턴

```java
// 패키지 구조: user/UserController, UserService, UserRepository, User(엔티티), UserErrorCode, dto/
@Tag(name = "user")
@RestController
@RequestMapping("/api/users")
class UserController {
    @Operation(summary = "내 정보")
    @GetMapping("/me")
    ApiResponse<UserResponse> me(...) { return ApiResponse.of(...); }
}

// 오류: 자기 패키지 enum
throw new BusinessException(UserErrorCode.EMAIL_DUPLICATED);   // → 409 {"error":{"code":"user_email_duplicated",...}}
```

- 다른 패키지 데이터가 필요하면 상대 **Service**를 호출한다. 남의 Repository를 직접 쓰지 않는다.
- DTO는 `record`. 엔티티를 응답으로 그대로 내보내지 않는다.
- 새 API에는 정상 1개, 오류 1개 이상 테스트를 같이 올린다.

## 8. 프론트가 알아야 할 것

- API는 `src/api/client.ts`의 `api.get/post/put/patch/delete/upload`만 쓴다. CSRF, 오류, 로그인 만료를 알아서 처리한다.
- API 목록과 형식은 swagger(`/swagger-ui/index.html`)가 기준이다. 필드는 `snake_case`로 온다.
- 서버 주소를 코드에 쓰지 않는다. 항상 `/api/...` 상대 경로.

## 9. AI 코딩 도구를 쓸 때

Claude Code, Cursor 등은 [AGENTS.md](../AGENTS.md)를 자동으로 읽는다.

- 세션을 시작하면 도구가 **GitHub 아이디와 작업 목표**를 먼저 묻는다. 그대로 답하면 담당 영역 안에서만 수정한다.
- 영역 밖, 공용 파일, API 형식, DB, 의존성을 건드려야 하면 도구가 멈추고 묻는다. **모르면 "아니오"하고 담당자에게 물어본다.**
- 커밋 전에 도구가 보여주는 `git status`를 꼭 본다.

## 10. 절대 하지 않는 것

- `main`, `develop`에 직접 push, `git push --force`
- `.env`, 비밀번호, 토큰, `.pem`, 서버 주소·계정, 버킷 이름을 파일에 적기 (공개 저장소다)
- 데이터(`.csv`, `.npy`), 모델(`.pt`, `.tar.gz`) 커밋
- 머지된 SQL 파일 수정, RDS에 직접 SQL 실행
- 테스트를 지우거나 건너뛰게 해서 CI 통과시키기

실수로 비밀값을 올렸으면 **바로 팀에 알린다.** 파일을 지워도 커밋 기록에 남아서 값 자체를 바꿔야 한다.

## 11. 자주 막히는 것

| 증상 | 원인 → 해결 |
|---|---|
| `docker ... npipe ... cannot find the file` | Docker Desktop이 꺼져 있다 → 실행 |
| `Communications link failure` | MySQL이 안 떴다 → `docker compose ps` |
| `Access denied for user` | 백엔드 터미널에 `.env` 값이 안 들어갔다 → 4장 환경변수 명령을 같은 터미널에서 |
| 로그인이 안 됨 / `RedisConnectionFailure` | Redis가 안 떴다 (세션이 Redis에 저장됨) |
| `Schema-validation: missing table` | 엔티티에 맞는 SQL이 `db/migration`에 없다 |
| `Migration checksum mismatch` | 이미 적용된 SQL을 고쳤다 → 7장 참고 |
| POST가 403 `csrf_invalid` | `api` 클라이언트를 안 쓰고 `fetch`를 직접 썼다 |
| PR에서 `ownership` 실패 | 담당 영역 밖 파일이 섞였다 → 빼거나 그 담당자 Approve |
| PR base가 `main` | `develop`으로 바꾼다 (배포 PR만 `main`) |
| `git am` / patch 경로 오류 | 경로를 `"..."`로 감싸고 전체 경로로 |

## 12. 용어

| 용어 | 뜻 |
|---|---|
| PR (Pull Request) | 내 브랜치를 `develop`에 합쳐 달라는 요청. 리뷰와 CI가 여기서 돈다 |
| Squash merge | 브랜치의 커밋 여러 개를 하나로 합쳐 병합. `develop` 기록이 깔끔해진다 |
| CI | PR마다 자동으로 빌드·테스트·검사를 돌리는 GitHub Actions |
| Flyway | SQL 파일로 DB 테이블 변경 이력을 관리하고, 서버 시작 시 자동 적용하는 도구 |
| CSRF 토큰 | 다른 사이트가 내 로그인으로 몰래 요청하는 걸 막는 값. 쓰기 요청에 헤더로 보낸다 |
| 세션 | 서버가 로그인 상태를 기억하는 방식. 여기서는 Redis에 저장한다 |
| GHCR | GitHub의 Docker 이미지 저장소. `main`에 병합되면 이미지가 여기 올라가고 EC2가 받아 간다 |
| 번들 | 학습된 모델 + 임계값 + 설정을 묶은 폴더. AI 서버가 시작할 때 읽는다 |
| mock 모드 | 모델 없이 정해진 가짜 결과를 주는 AI 서버 모드. 개발 중 연동 테스트용 |
