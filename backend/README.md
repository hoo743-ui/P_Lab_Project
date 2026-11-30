# backend

Spring Boot 서버. 로그인·권한, 업로드, 분석 결과 저장·조회를 맡는다.

| 항목 | 값 |
|---|---|
| Java | 21 |
| Spring Boot | 3.5.16 |
| Gradle | 8.14.3 (Wrapper) |
| 포트 | 8080 |
| 기본 패키지 | `com.plab.backend` |

## 실행

1. 레포 루트에서 `docker compose up -d` 로 MySQL, Redis를 띄운다.
2. 루트 `.env` 의 값을 실행 환경변수로 넣는다. (IntelliJ: Run 설정의 Environment variables)
3. 이 폴더에서 실행한다.

```bash
./gradlew bootRun      # Windows: gradlew.bat bootRun
```

확인: `http://127.0.0.1:8080/api/health` → `{"data":{"status":"ok"}}`

## 테스트

```bash
./gradlew build
```

테스트는 메모리 DB(H2)를 써서 MySQL 없이 돈다. CI도 같은 명령을 실행한다.

## 패키지 구조

```text
com.plab.backend
├── global/          # 공용: 설정, 공통 응답. 고칠 때는 따로 작은 PR로
│   ├── config/
│   └── response/
├── health/          # 동작 확인용
└── (기능별 패키지)   # auth, user, equipment, upload, analysis ...
```

기능은 패키지 단위로 나눠 담당을 정한다. 자세한 규칙은 루트 `CONTRIBUTING.md`.
