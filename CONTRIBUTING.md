# 협업 가이드

전체 구조와 버전은 [README](README.md), 처음 세팅부터 첫 PR까지는 [온보딩 안내](docs/ONBOARDING.md)를 본다. 이 문서는 "어떻게 작업해서 올리는가"의 규칙만 다룬다.

## 처음 한 번

1. GitHub 초대를 수락하고, 관리자에게 GitHub 아이디를 알려 담당 영역(`owners.json`)에 등록받는다.
2. Docker Desktop, Git, (백엔드) JDK 21, (프론트) Node 20.19+를 설치한다.
3. 레포를 받고 `develop`으로 이동한다.

```bash
git clone https://github.com/hoo743-ui/P_Lab_Project.git
cd P_Lab_Project
git checkout develop
cp .env.example .env        # 로컬용 기본값이 들어 있어 그대로 쓰면 된다
docker compose up -d        # MySQL, Redis 실행
```

백엔드 실행은 [backend/README.md](backend/README.md)를 본다.

## 작업 흐름

`main`과 `develop`에는 직접 push할 수 없다. 모든 변경은 PR로 들어간다.

```bash
git checkout develop && git pull          # 1. 최신 develop에서 시작
git checkout -b feat/csv-upload           # 2. 작업 브랜치 생성
# ... 작업 ...
git add -A && git commit -m "feat(backend): CSV 업로드 API 추가"
git push -u origin feat/csv-upload        # 3. push
```

4. GitHub에서 PR을 연다. base는 `develop`이다 (기본 브랜치라 자동으로 잡힌다. 다른 값이면 고친다).
5. CI 5개(`ai`, `backend`, `front`, `secrets-check`, `ownership`)가 통과하면 **Squash and merge**로 병합한다. 담당 영역 밖의 파일이 있으면 `ownership`이 실패하고, 그 영역 담당자가 Approve하면 다시 돌아 통과한다.
6. 병합된 브랜치는 자동으로 지워진다. 로컬에서는 `git checkout develop && git pull` 후 새 브랜치를 딴다.

`develop` → `main` 병합은 배포할 때만 하고, **Merge commit** 방식으로 한다. 병합 후 CI의 `publish`(이미지 3개)가 끝나면 EC2에서 `deploy.sh`를 실행한다. `main` → `develop` PR은 만들지 않는다.

## 브랜치 이름

`종류/짧은-설명` 형식으로 쓴다.

| 종류 | 용도 | 예시 |
|---|---|---|
| `feat` | 기능 추가 | `feat/login-api` |
| `fix` | 버그 수정 | `fix/upload-timeout` |
| `docs` | 문서 | `docs/api-spec` |
| `chore` | 설정, 의존성 | `chore/gradle-setup` |
| `ci` | GitHub Actions, 배포 | `ci/front-image` |

## 커밋 메시지

`종류(영역): 내용` 형식으로 쓴다. 영역은 `ai`, `backend`, `front`, `deploy` 중 하나.

```text
feat(backend): 로그인 API 추가
fix(front): 업로드 버튼 중복 클릭 방지
docs(ai): 내부 API 응답 예시 추가
```

Squash 병합이라 PR 제목이 최종 커밋 메시지가 된다. **PR 제목도 같은 형식으로 쓴다.**

## PR 규칙

- PR 하나에는 한 가지 작업만 담는다.
- 브랜치는 1~2일 안에 병합한다. 오래 둘수록 충돌이 커진다.
- 공용 파일(`build.gradle`, `application.yml`, `global/` 아래, `package.json`, `docker-compose.yml`)만 고치는 변경은 기능 PR에 섞지 말고 따로 작게 올려 먼저 병합한다.
- API 요청·응답 형식을 바꾸면 PR 본문에 변경 전과 후를 적고 상대 파트에 알린다.
- CI가 빨간불이면 해당 job 로그에서 `error:` 줄을 찾아 고친 뒤 같은 브랜치에 다시 push한다. PR을 새로 만들 필요 없다.

## develop 최신 내용 반영과 충돌

PR을 올리기 전, 그리고 "This branch is out-of-date"가 뜨면 아래를 실행한다.

```bash
git fetch origin
git merge origin/develop
```

- 자동으로 합쳐지면 그대로 push한다.
- 충돌이 나면 파일 안의 `<<<<<<<`, `=======`, `>>>>>>>` 표시 구간을 정리하고 `git add -A && git commit` 후 push한다.
- 상대가 고친 부분이면 혼자 한쪽을 골라 덮지 말고 그 사람과 같이 본다.

## 백엔드 규칙

### 담당 패키지

| 담당 | 패키지 (`com.plab.backend.` 아래) |
|---|---|
| 백엔드 A | `user`(로그인 포함), `equipment`, `judgment`, `inspection` |
| 백엔드 B | `upload`, `analysis`, `dashboard` |
| 공용 | `global` (설정, 보안, 예외, 응답 형식, AI 호출) |

- 자기 패키지 안에서는 자유롭게 작업한다.
- `global/`, `application.yml`, `build.gradle`은 공용 파일이다. 고칠 때는 그 변경만 담은 작은 PR로 올리고 다른 백엔드에게 먼저 말한다.
- 엔티티는 그 테이블을 책임지는 패키지에 둔다. 다른 패키지의 데이터가 필요하면 상대 패키지의 Service를 호출한다. 남의 Repository를 직접 쓰지 않는다.
- 로컬 DB는 각자 PC에서 `docker compose up -d`로 띄운다.

### 패키지 안 구조

```text
user/
├── UserController.java
├── UserService.java
├── UserRepository.java
├── User.java            # 엔티티
└── dto/                 # 요청·응답 record
```

### 코드 규칙

- 성공 응답: `ApiResponse.of(data)` → `{ "data": ... }`
- 오류: `throw new BusinessException(CommonErrorCode.NOT_FOUND)` → `{ "error": { "code", "message" } }`.
- 기능별 오류 코드는 **자기 패키지에 enum을 만들어** 추가한다. 예: `user/UserErrorCode implements ErrorCode`. 공용 `CommonErrorCode`는 여러 기능이 같이 쓰는 코드만 둔다. 이렇게 하면 두 사람이 같은 파일을 고칠 일이 없다.
- 코드 문자열은 소문자 snake_case이고, 겹치지 않게 도메인 단어를 앞에 붙인다. 예: `user_email_duplicated`, `analysis_not_ready`
- JSON 필드는 snake_case로 자동 변환된다. 자바 코드는 camelCase로 쓴다.
- DTO는 `record`로 만든다. 엔티티를 응답으로 그대로 내보내지 않는다.
- AI 호출은 `AiClient.predict(csvBytes)`만 쓴다.
- 엔티티는 `BaseTimeEntity`를 상속한다 (`created_at`, `updated_at` 자동). 테이블 SQL에 두 컬럼을 넣는다.
- S3는 `S3Client`를 주입받아 쓴다. 버킷 이름은 `storage.s3.bucket`. 접근 키는 쓰지 않는다.
- API를 만들면 `/swagger-ui/index.html`에 자동으로 나온다. 컨트롤러에 `@Tag`, 메서드에 `@Operation(summary = "...")`를 붙인다. 프론트는 이 문서를 보고 연결한다.
- 로그인 세션은 Redis에 저장된다. 로컬에서도 Redis가 떠 있어야 로그인이 된다.
- 쓰기 요청(POST, PUT, PATCH, DELETE)에는 CSRF 토큰이 필요하다. 프론트는 `GET /api/auth/csrf`를 먼저 호출한다.
- 로그인 API는 인증 성공 후 `securityContextRepository.saveContext(...)`로 세션에 저장한다.

### DB 변경

- `ddl-auto`는 `validate`다. 엔티티가 테이블과 다르면 서버가 뜨지 않는다.
- 테이블은 Flyway로 관리한다. **SQL 파일을 추가하면 서버가 뜰 때 로컬과 RDS에 자동 적용**된다.
- 위치: `backend/src/main/resources/db/migration/<자기 패키지>/` (예: `user/`, `analysis/`). 자기 폴더만 쓴다.
- 파일 이름: `V{날짜}_{시분}__{설명}.sql` (예: `V20261203_1430__create_user.sql`). 시간까지 넣어서 두 사람이 같은 번호를 쓰지 않게 한다.
- **develop에 머지된 SQL 파일은 절대 고치지 않는다.** 바꿀 게 있으면 새 파일(`ALTER TABLE ...`)을 추가한다. 고치면 서버가 checksum 오류로 안 뜬다.
- 테이블을 바꿀 때는 SQL 파일과 엔티티를 같은 PR에 올린다. 다른 패키지 테이블을 참조(외래키)하면 그 테이블이 먼저 머지된 뒤에 올린다.
- 머지 전 내 SQL을 고쳐서 로컬이 checksum 오류가 나면 로컬 DB를 비운다: `docker compose down -v && docker compose up -d`
- 운영 DB(RDS)는 직접 고치지 않는다. 바꿔야 하면 단톡에 먼저 공유한다.

### 테스트

- 테스트는 H2로 돈다. MySQL·Redis 없이 `./gradlew build`가 통과해야 한다.
- CI는 추가로 MySQL 8.4에 `db/migration` SQL을 실제로 적용하고 엔티티와 맞는지 검사한다(`MigrationMySqlTest`). 로컬 H2에서 통과해도 여기서 실패할 수 있다.
- 새 API에는 정상 1개, 오류 1개 이상의 테스트를 같이 올린다.

## 올리면 안 되는 것

이 저장소는 공개 저장소다. 아래는 `.gitignore`와 CI(`secrets-check`)가 막는다.

- 비밀값: `.env`, 비밀번호, 키 파일(`.pem`), 토큰
- 접속 정보: 서버 주소, 계정 이름, 클라우드 계정 번호, 버킷 이름
- 데이터: 원본 CSV, 가공 데이터(`.npy`)
- 모델: 가중치(`.pt`, `.pth`), 번들(`.tar.gz`)
- 빌드 결과: `backend/build/`, `backend/bin/`, `front/dist/`, `node_modules/`

실수로 올렸으면 바로 팀에 알리고 해당 비밀값을 바꾼다. 파일을 지워도 커밋 기록에 남는다.

커밋하기 전에 `git status`로 올라갈 파일을 한 번 확인한다.