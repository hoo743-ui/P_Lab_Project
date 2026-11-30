cat > CONTRIBUTING.md <<'CONTRIB_EOF'
# 협업 가이드

전체 구조와 버전은 [README](README.md)를 본다. 이 문서는 "어떻게 작업해서 올리는가"만 다룬다.

## 처음 한 번

1. GitHub 초대를 수락한다.
2. Docker Desktop을 설치한다.
3. 레포를 받고 `develop`으로 이동한다.

```bash
git clone https://github.com/hoo743-ui/P_Lab_Project.git
cd P_Lab_Project
git checkout develop
cp .env.example .env        # 값은 팀에서 따로 전달받아 채운다
docker compose up -d        # MySQL, Redis 실행
```

## 작업 흐름

`main`과 `develop`에는 직접 push할 수 없다. 모든 변경은 PR로 들어간다.

```bash
git checkout develop && git pull          # 1. 최신 develop에서 시작
git checkout -b feat/csv-upload           # 2. 작업 브랜치 생성
# ... 작업 ...
git add -A && git commit -m "feat(backend): CSV 업로드 API 추가"
git push -u origin feat/csv-upload        # 3. push
```

4. GitHub에서 PR을 연다. **base는 `develop`** 으로 바꾼다. (기본값이 `main`으로 잡힌다)
5. CI 4개(`ai`, `backend`, `front`, `secrets-check`)가 통과하면 병합한다.
6. 병합된 브랜치는 지운다.

`develop` → `main` 병합은 발표·배포 시점에만 하고, Merge commit 방식으로 한다.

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

## PR 규칙

- PR 하나에는 한 가지 작업만 담는다.
- 브랜치는 1~2일 안에 병합한다. 오래 둘수록 충돌이 커진다.
- 공용 파일(`build.gradle`, `application.yml`, `SecurityConfig`, 공통 응답 클래스, `package.json`)만 고치는 변경은 기능 PR에 섞지 말고 따로 작게 올려 먼저 병합한다.
- API 요청·응답 형식을 바꾸면 PR 본문에 변경 전과 후를 적고 상대 파트에 알린다.

## develop 최신 내용 반영과 충돌

PR을 올리기 전, 그리고 "This branch is out-of-date"가 뜨면 아래를 실행한다.

```bash
git fetch origin
git merge origin/develop
```

- 자동으로 합쳐지면 그대로 push한다.
- 충돌이 나면 파일 안의 `<<<<<<<`, `=======`, `>>>>>>>` 표시 구간을 정리하고 `git add -A && git commit` 후 push한다.
- 상대가 고친 부분이면 혼자 한쪽을 골라 덮지 말고 그 사람과 같이 본다.

## 백엔드 2인 작업

- 한 명이 Gradle 뼈대와 공용 파일을 먼저 올린 뒤에 각자 브랜치를 딴다.
- 패키지를 기능 단위(`auth/`, `user/`, `upload/`, `analysis/` 등)로 나누고 담당을 정한다. 계층(`controller/`, `service/`)으로 나누면 같은 폴더를 계속 같이 건드리게 된다.
- 테이블 구조는 먼저 합의하고, 엔티티는 그 테이블 담당자만 수정한다.
- 로컬 DB는 각자 PC에서 `docker compose up -d`로 띄운다.

## 올리면 안 되는 것

이 저장소는 공개 저장소다. 아래는 `.gitignore`와 CI(`secrets-check`)가 막는다.

- 비밀값: `.env`, 비밀번호, 키 파일(`.pem`), 토큰
- 접속 정보: 서버 주소, 계정 이름, 클라우드 계정 번호, 버킷 이름
- 데이터: 원본 CSV, 가공 데이터(`.npy`)
- 모델: 가중치(`.pt`, `.pth`), 번들(`.tar.gz`)

실수로 올렸으면 바로 팀에 알리고 해당 비밀값을 바꾼다. 파일을 지워도 커밋 기록에 남는다.

## Docker 이미지 추가 (백엔드, 프론트)

`main`에 병합되면 CI의 `publish`가 폴더별 이미지를 GHCR에 올린다. 폴더에 `Dockerfile`이 있어야 그 폴더의 이미지가 만들어진다. 아래 파일을 각 폴더에 추가한다.

### `backend/Dockerfile`

```dockerfile
FROM eclipse-temurin:21-jdk AS build
WORKDIR /app
COPY . .
RUN chmod +x gradlew && ./gradlew bootJar --no-daemon -x test

FROM eclipse-temurin:21-jre
WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
```

- `build.gradle`에 `jar { enabled = false }`를 넣어 jar가 하나만 만들어지게 한다.
- 포트는 8080 기준이다. 다르게 쓰면 이 파일과 `front/nginx.conf`를 같이 고친다.
- DB·Redis·AI 서버 주소는 환경변수(`SPRING_DATASOURCE_URL`, `SPRING_DATA_REDIS_HOST`, `AI_SERVER_URL`)로 받는다. 값은 `deploy/docker-compose.prod.yml` 참고.

### `front/Dockerfile`

```dockerfile
FROM node:20-slim AS build
WORKDIR /app
COPY package*.json ./
RUN npm ci
COPY . .
RUN npm run build

FROM nginx:stable-alpine
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY --from=build /app/dist /usr/share/nginx/html
EXPOSE 80
```

빌드 결과 폴더는 `dist`(Vite) 기준이다. 다르면 `COPY --from=build` 줄의 경로를 고친다.

### `front/nginx.conf`

```nginx
server {
    listen 80;
    client_max_body_size 100m;

    location /api/ {
        proxy_pass http://backend:8080;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_read_timeout 300s;
    }

    location / {
        root /usr/share/nginx/html;
        try_files $uri /index.html;
    }
}
```

프론트 코드에서 API 주소는 `/api/...` 같은 상대 경로로 호출한다. 서버 주소를 코드에 적지 않는다.
CONTRIB_EOF