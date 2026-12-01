# front

React 프론트엔드. 배포 시에는 Nginx 이미지에 빌드 결과를 담아 제공한다.

| 항목 | 값 |
|---|---|
| Node | 20 (20.19 이상) |
| React | 19.2.0 |
| TypeScript | 5.9.3 |
| Vite | 7.2.2 |
| 개발 서버 포트 | 5173 |

## 실행

```bash
npm ci
npm run dev
```

`http://127.0.0.1:5173` 에서 확인한다. `/api`로 시작하는 요청은 로컬 Spring Boot(8080)로 넘어간다. (`vite.config.ts`)

## 빌드

```bash
npm run build
```

타입 검사 후 `dist/` 에 결과가 만들어진다. CI도 같은 명령을 실행한다.

## API 호출

백엔드 호출은 `src/api/client.ts`의 `api`만 쓴다. `fetch`를 직접 쓰지 않는다.

```ts
import { api, ApiError, setUnauthorizedHandler } from './api/client'

setUnauthorizedHandler(() => { /* 로그인 화면으로 이동 */ })   // 앱 시작 시 한 번

const me = await api.get<User>('/users/me')                   // 실제 요청: GET /api/users/me
await api.post('/auth/login', { email, password })
const result = await api.upload<UploadResult>('/uploads', file)

try { ... } catch (e) {
  if (e instanceof ApiError && e.code === 'csv_invalid') { /* e.message 표시 */ }
}
```

| 알아서 처리하는 것 | 내용 |
|---|---|
| 응답 꺼내기 | `{ "data": ... }`에서 `data`만 돌려준다 |
| 오류 | `{ "error": { "code", "message" } }`를 `ApiError`로 던진다. `e.status`, `e.code`, `e.message` |
| CSRF | POST·PUT·PATCH·DELETE에 `X-XSRF-TOKEN`을 붙이고, 만료되면 다시 받아 한 번 재시도 |
| 로그인 만료 | 401이면 `setUnauthorizedHandler`로 등록한 함수 호출 |
| 세션 쿠키 | `SESSION` 쿠키를 같은 주소로 자동 전송 |

필드 이름은 백엔드 규칙대로 `snake_case`로 온다. (`health_index`, `alarm_hours`)

**API 목록과 요청·응답 형식**은 백엔드를 띄운 뒤 `http://127.0.0.1:8080/swagger-ui/index.html`에서 본다. 백엔드 코드에서 자동으로 만들어지는 문서라 항상 최신이다. 화면만 먼저 만들 때는 swagger의 응답 예시로 가짜 데이터를 만든다.

## 규칙

- API는 `/api/...` 같은 상대 경로로 호출한다. 서버 주소를 코드에 적지 않는다.
- 패키지를 추가하면 `package-lock.json` 도 같이 커밋한다.
- `nginx.conf`, `Dockerfile` 은 배포 구조와 맞물려 있으니 고칠 때 따로 작은 PR로 올린다.
