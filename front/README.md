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

## 규칙

- API는 `/api/...` 같은 상대 경로로 호출한다. 서버 주소를 코드에 적지 않는다.
- 패키지를 추가하면 `package-lock.json` 도 같이 커밋한다.
- `nginx.conf`, `Dockerfile` 은 배포 구조와 맞물려 있으니 고칠 때 따로 작은 PR로 올린다.
