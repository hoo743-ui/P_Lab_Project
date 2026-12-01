# db/migration (Flyway)

백엔드가 뜰 때 이 폴더 아래의 `V*.sql` 중 **아직 적용 안 된 것만** 순서대로 적용한다.
로컬 MySQL과 RDS 모두 같다. 사람이 DB에 직접 SQL을 넣지 않는다.

## 폴더 = 담당 패키지

```
db/migration/
├── user/          백엔드 A
├── equipment/     백엔드 A
├── judgment/      백엔드 A
├── inspection/    백엔드 A
├── upload/        백엔드 B
├── analysis/      백엔드 B
└── dashboard/     백엔드 B
```

폴더는 필요할 때 만든다. 자기 폴더에만 파일을 추가한다 (`ownership` 체크가 검사한다).

## 파일 이름

```
V{yyyyMMdd}_{HHmm}__{설명}.sql
V20261203_1430__create_user.sql
V20261204_0910__add_user_role.sql
```

- 날짜·시간은 **파일을 만든 시각**. 두 사람이 같은 이름을 쓰지 않게 한다.
- 밑줄은 버전 뒤에 **두 개**(`__`).
- 적용 순서는 이름(시간)순이다. 외래키로 참조하는 테이블보다 **뒤 시간**이어야 한다.

## 규칙

1. **develop에 머지된 파일은 고치지 않는다.** 바꿀 게 있으면 새 파일에 `ALTER TABLE`을 쓴다.
2. 엔티티와 같은 PR에 올린다 (`ddl-auto: validate`라서 다르면 서버가 안 뜬다).
3. MySQL 문법으로 쓴다. 문자셋은 DB 기본값(utf8mb4_unicode_ci)을 따르므로 따로 안 적어도 된다.
4. `DROP TABLE`, 데이터 삭제는 단톡에 먼저 공유한다.

## 예시

```sql
-- user/V20261203_1430__create_user.sql
CREATE TABLE users (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    email       VARCHAR(255) NOT NULL UNIQUE,
    password    VARCHAR(255) NOT NULL,
    name        VARCHAR(50)  NOT NULL,
    created_at  DATETIME(6)  NOT NULL,   -- BaseTimeEntity
    updated_at  DATETIME(6)  NOT NULL    -- BaseTimeEntity
);
```

## 확인

- CI(`backend`)가 MySQL 8.4에 전부 적용하고 엔티티와 맞는지 검사한다.
- DB에서: `SELECT version, description, success FROM flyway_schema_history;`
