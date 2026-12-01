# backend/db/init

로컬 MySQL 컨테이너가 **처음 만들어질 때** 이 폴더의 `.sql` 파일을 이름순으로 실행한다. (`docker-compose.yml`에서 연결)

- 테이블 정의는 담당 영역별로 파일을 나눠서 같은 파일을 동시에 고치지 않게 한다.
  ```
  00_common.sql       공용 (필요할 때만)
  10_user.sql         백엔드 A: user
  20_equipment.sql    백엔드 A: equipment
  30_upload.sql       백엔드 B: upload
  40_analysis.sql     백엔드 B: analysis (anomaly_intervals, anomaly_scores 포함)
  50_judgment.sql     백엔드 A: judgment (analysis를 참조하므로 그 뒤 번호)
  60_inspection.sql   백엔드 A: inspection
  90_seed.sql         초기 데이터 (설비 목록 등)
  ```
- 외래키로 참조하는 테이블은 **번호가 더 뒤인 파일**에 둔다.
- 테이블을 바꾸면 엔티티와 같은 PR에서 고친다 (`ddl-auto: validate`).
- 로컬에 다시 적용하려면 `docker compose down -v && docker compose up -d` (로컬 데이터가 지워진다).
- RDS(배포)에는 자동으로 들어가지 않는다. 같은 파일을 순서대로 수동 적용한다.
