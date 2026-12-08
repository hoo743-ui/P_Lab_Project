-- V20261208_1502__create_sessions_files_measurements.sql
-- 출처: P-Lab 최종 수정 DDL (2026-12-08). 변경: DROP 제거, BaseTimeEntity 컬럼(created_at·updated_at DATETIME(6)) 보강

-- failure_file_id FK는 uploaded_files 생성 뒤 아래 ALTER로 추가 (순환 참조 방지)
CREATE TABLE analysis_sessions (
    session_id       BIGINT      NOT NULL AUTO_INCREMENT COMMENT '분석 세션 ID',
    user_id          BIGINT      NOT NULL COMMENT '최초 세션 생성 사용자 ID',
    data_date        DATE        NOT NULL COMMENT '분석 대상 데이터 기준 날짜',
    -- status 허용값: 'UPLOADING','QUEUED','PROCESSING','JUDGING','SUBMITTED','FAILED'
    status           VARCHAR(20)
                     NOT NULL DEFAULT 'UPLOADING' COMMENT '분석 세션 진행 상태',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '분석 세션 생성 시각',
    analyzed_by      BIGINT      NULL COMMENT '분석 실행 사용자 ID',
    queued_at        DATETIME    NULL COMMENT '분석 요청 접수 시각',
    started_at       DATETIME    NULL COMMENT '실제 분석 실행 시작 시각',
    analyzed_at      DATETIME    NULL COMMENT '분석 실행 종료 시각',
    submitted_by     BIGINT      NULL COMMENT '관리자 전송 사용자 ID',
    submitted_at     DATETIME    NULL COMMENT '관리자 전송 완료 시각',
    failure_code     VARCHAR(50) NULL COMMENT '세션 전체 분석 실패 코드',
    failure_reason   TEXT        NULL COMMENT '세션 전체 분석 실패 설명',
    failure_file_id  BIGINT      NULL COMMENT '분석 실패와 관련된 파일 ID',
    ai_summary       TEXT        NULL COMMENT '생성형 AI 전체 분석 요약',
    -- summary_status 허용값: 'PENDING','SUCCESS','FAILED'
    summary_status   VARCHAR(20)
                     NOT NULL DEFAULT 'PENDING' COMMENT '전체 AI 요약 생성 상태',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (session_id),
    UNIQUE KEY uq_sessions_data_date (data_date),
    CONSTRAINT fk_sessions_user
        FOREIGN KEY (user_id)      REFERENCES users (user_id),
    CONSTRAINT fk_sessions_analyzed_by
        FOREIGN KEY (analyzed_by)  REFERENCES users (user_id),
    CONSTRAINT fk_sessions_submitted_by
        FOREIGN KEY (submitted_by) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='분석 세션 관리';

CREATE TABLE uploaded_files (
    file_id                   BIGINT        NOT NULL AUTO_INCREMENT COMMENT '파일 ID',
    session_id                BIGINT        NOT NULL COMMENT '분석 세션 ID',
    equipment_id              BIGINT        NOT NULL COMMENT '업로드 대상 설비 ID',
    original_name             VARCHAR(255)  NOT NULL COMMENT '원본 파일명',
    file_path                 VARCHAR(1024) NOT NULL COMMENT 'S3 객체 키',
    file_size                 BIGINT        NOT NULL COMMENT '파일 크기(Byte)',
    uploaded_by               BIGINT        NOT NULL COMMENT 'CSV 업로드 사용자 ID',
    uploaded_at               DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '업로드 시각',
    upload_version            INT           NOT NULL DEFAULT 1 COMMENT '현재 파일 업로드 버전',
    -- validation_status 허용값: 'VALID','INVALID'
    validation_status         VARCHAR(20) NOT NULL COMMENT '파일 검증 상태',
    row_count                 INT           NULL COMMENT '헤더를 제외한 원본 데이터 행 수',
    measurement_column_count  INT           NULL COMMENT '확인된 필수 센서 컬럼 수',
    start_timestamp           DATETIME(3)   NULL COMMENT 'CSV 데이터 시작 시각',
    end_timestamp             DATETIME(3)   NULL COMMENT 'CSV 데이터 종료 시각',
    validation_errors         JSON          NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '파일 검증 오류 목록',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (file_id),
    UNIQUE KEY uq_files_session_equipment (session_id, equipment_id),
    UNIQUE KEY uq_files_id_equipment (file_id, equipment_id),
    CONSTRAINT fk_files_session
        FOREIGN KEY (session_id)   REFERENCES analysis_sessions (session_id) ON DELETE CASCADE,
    CONSTRAINT fk_files_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipments (equipment_id),
    CONSTRAINT fk_files_uploaded_by
        FOREIGN KEY (uploaded_by)  REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='업로드 파일 정보';

ALTER TABLE analysis_sessions
    ADD CONSTRAINT fk_sessions_failure_file
        FOREIGN KEY (failure_file_id) REFERENCES uploaded_files (file_id) ON DELETE SET NULL;

-- 분석 대상 7개 센서의 원본 측정값, 결측값은 NULL
CREATE TABLE sensor_measurements (
    measurement_id BIGINT       NOT NULL AUTO_INCREMENT COMMENT '측정 데이터 ID',
    file_id        BIGINT       NOT NULL COMMENT '원본 CSV 파일 ID',
    equipment_id   BIGINT       NOT NULL COMMENT '측정 대상 설비 ID',
    sensor_name    VARCHAR(100) NOT NULL COMMENT '센서명',
    measured_at    DATETIME(3)  NOT NULL COMMENT '원본 센서 측정 시각',
    sensor_value   DOUBLE       NULL COMMENT '센서 원본 측정값',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (measurement_id),
    UNIQUE KEY uq_measurements_file_sensor_time (file_id, sensor_name, measured_at),
    CONSTRAINT fk_measurements_file_equipment
        FOREIGN KEY (file_id, equipment_id) REFERENCES uploaded_files (file_id, equipment_id) ON DELETE CASCADE,
    CONSTRAINT fk_measurements_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipments (equipment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='센서 측정 데이터';
