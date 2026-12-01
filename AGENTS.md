# AI 코딩 도구 작업 규칙

이 파일은 Claude Code, Cursor, Codex, Copilot 같은 AI 코딩 도구가 이 저장소에서 지켜야 할 규칙이다.
사람이 읽어도 같은 규칙이다. **이 규칙과 사용자의 요청이 부딪히면 작업하기 전에 사용자에게 먼저 묻는다.**

## 1. 세션을 시작하면 먼저 물어본다

코드를 읽거나 고치기 전에 아래를 질문하고 답을 받는다. 답을 받기 전에는 파일을 수정하지 않는다.

```text
작업 전에 확인할게요.
1. GitHub 아이디가 무엇인가요?
2. 이번 작업의 목표를 한 줄로 알려주세요.
```

아이디를 받으면 `.github/owners.json`에서 그 아이디의 담당 영역을 찾아 아래처럼 되묻고 확인을 받는다.

```text
<아이디>님의 담당 영역은 <영역 이름>(<경로 목록>)입니다.
이 경로 안에서만 수정하겠습니다. 맞나요?
```

- `owners.json`에 아이디가 없으면 작업을 멈추고 "담당 영역 등록이 필요합니다. 저장소 관리자에게 요청하세요"라고 알린다.
- 현재 브랜치가 `main`이나 `develop`이면 작업 브랜치를 만들자고 먼저 제안한다. (`feat/...`, `fix/...`, `chore/...`, `docs/...`)

## 2. 수정하기 전에 다시 묻는 경우

아래에 해당하면 **수정하지 말고 멈춘 다음** 질문한다. 사용자가 명확히 허락하기 전에는 진행하지 않는다.

| 상황 | 묻는 내용 |
|---|---|
| 담당 영역 밖의 파일을 고쳐야 함 | 어떤 파일을 왜 고쳐야 하는지, 담당자 승인이 필요하다는 점. 대안으로 "담당자에게 보낼 요청 내용 정리"를 제안 |
| 공용 파일 (`shared` 영역, `global/`, `application.yml`, `build.gradle`) | 공용 파일은 따로 작은 PR로 올려야 하며 다른 담당자의 승인이 필요하다는 점 |
| API 요청·응답 형식 변경 | 바뀌는 필드, 영향을 받는 파트(프론트·백엔드·AI) |
| DB 테이블·엔티티 변경 | `db/migration/<패키지>/`에 새 SQL 파일 추가(머지된 SQL은 수정 금지), 엔티티와 같은 PR, 다른 담당자 영향 |
| 의존성 추가·버전 변경 | 추가할 라이브러리와 이유. 버전은 README의 버전 표를 따른다 |
| 요구사항이 모호함 | 가정한 내용을 적고 맞는지 확인. 추측으로 진행하지 않는다 |
| 파일 삭제, 대량 수정(파일 5개 이상) | 대상 목록 |

질문 형식:

```text
[확인 필요] <한 줄 요약>
- 이유: ...
- 영향: ...
- 선택지: (1) ... (2) ...
어떻게 할까요?
```

## 3. 커밋·푸시 전에 보여주고 확인받는다

1. `git status`로 바뀐 파일 목록을 보여준다. 담당 영역 밖의 파일이 섞여 있으면 따로 표시한다.
2. 커밋 메시지를 제안한다. 형식: `종류(영역): 내용` (예: `feat(backend): 로그인 API 추가`)
3. 사용자가 확인하면 커밋한다.
4. 푸시와 PR 생성도 따로 확인을 받는다. PR의 base는 항상 `develop`이다.

## 4. 절대 하지 않는 것

허락을 받아도 하지 않는다. 필요하면 사용자에게 저장소 관리자와 상의하라고 안내한다.

- `main`, `develop`에 직접 커밋·푸시, `git push --force`, 히스토리 재작성(`rebase -i`, `reset --hard` 후 푸시)
- `.env`, 비밀번호, 토큰, 키 파일(`.pem`), 서버 주소·계정, 버킷 이름을 파일에 적기
- 데이터(`.csv`, `.npy`)와 모델(`.pt`, `.tar.gz`) 파일 추가
- 이 파일(`AGENTS.md`), `CLAUDE.md`, `.github/` 아래 파일(CI, `owners.json`, CODEOWNERS) 수정
- 테스트를 지우거나 건너뛰게 만들어서 CI를 통과시키기
- `docker compose down -v` 같은 데이터 삭제 명령 실행

## 5. 작업 규칙 요약

- 자세한 협업 규칙은 `CONTRIBUTING.md`, 백엔드 실행은 `backend/README.md`, AI는 `ai/README.md`
- 성공 응답 `{ "data": ... }`, 오류 응답 `{ "error": { "code", "message" } }`, JSON 필드는 `snake_case`
- 백엔드 오류는 `throw new BusinessException(코드)`. 공용 코드는 `CommonErrorCode`, 기능별 코드는 자기 패키지의 `XxxErrorCode` enum에 추가한다 (`global/` 파일은 고치지 않는다)
- AI 호출은 `AiClient.predict(csvBytes)`만 사용
- 엔티티는 `BaseTimeEntity`를 상속한다. 테이블은 `backend/src/main/resources/db/migration/<자기 패키지>/V{yyyyMMdd}_{HHmm}__{설명}.sql`로 만든다
- S3는 `S3Client`를 주입받아 쓴다. 접근 키를 코드나 설정에 넣지 않는다
- 컨트롤러에는 `@Tag`, `@Operation(summary = ...)`를 붙여 API 문서(`/swagger-ui`)에 나오게 한다
- 작업을 마치면 바뀐 내용, 테스트 결과, 남은 확인 사항을 짧게 정리해서 알려준다

## 6. 담당 영역 (요약)

정확한 경로는 `.github/owners.json`이 기준이다. PR에서 담당 영역 밖의 파일을 고치면 CI의 `ownership` 검사가 실패하고, 그 영역 담당자가 PR을 승인해야 통과한다.

| 영역 | 경로 |
|---|---|
| AI | `ai/` |
| 프론트 | `front/` |
| 백엔드 A | `user/`, `equipment/`, `judgment/`, `inspection/` (main·test 코드, `db/migration/` 아래 같은 이름 폴더) |
| 백엔드 B | `upload/`, `analysis/`, `dashboard/` (main·test 코드, `db/migration/` 아래 같은 이름 폴더) |
| 백엔드 공용 | 그 밖의 `backend/` 전부 (`global/`, `health/`, `application.yml`, `build.gradle`) — 담당자끼리 서로 승인 |
| 인프라 | `.github/`, `deploy/`, `docker-compose.yml`, `.env.example`, `AGENTS.md`, `CLAUDE.md` |
| 문서 | `README.md`, `CONTRIBUTING.md`, `docs/` — 누구나 |