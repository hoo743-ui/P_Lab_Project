-- V20261208_1503__create_analysis_results.sql
-- 출처: P-Lab 최종 수정 DDL (2026-12-08). 변경: DROP 제거, BaseTimeEntity 컬럼(created_at·updated_at DATETIME(6)) 보강

CREATE TABLE analysis_results (
    result_id           BIGINT        NOT NULL AUTO_INCREMENT COMMENT '분석 결과 ID',
    session_id          BIGINT        NOT NULL COMMENT '분석 세션 ID',
    equipment_id        BIGINT        NOT NULL COMMENT '분석 대상 설비 ID',
    file_id             BIGINT        NOT NULL COMMENT '현재 분석 대상 CSV 파일 ID',
    -- status 허용값: 'QUEUED','RUNNING','COMPLETED','WAITING_FOR_USER_ACTION','FAILED','EXCLUDED'
    status              VARCHAR(30)
                        NOT NULL DEFAULT 'QUEUED' COMMENT '호기별 분석 진행 상태',
    -- ai_status 허용값: 'normal','anomaly','sensor_frozen','insufficient_data'
    ai_status           VARCHAR(30)
                        NULL DEFAULT NULL COMMENT 'FastAPI 설비별 AI 판정 상태',
    -- data_status 허용값: 'ok','sensor_frozen','insufficient_data'
    data_status         VARCHAR(30)
                        NULL DEFAULT NULL COMMENT '데이터 판정 상태',
    bundle_version      VARCHAR(100)  NULL COMMENT '분석에 사용한 AI 모델 버전',
    health_index        DECIMAL(5,2)  NULL COMMENT '설비 건강지수',
    -- risk_level 허용값: 'NORMAL','WARNING','DANGER','UNANALYZED'
    risk_level          VARCHAR(20)
                        NULL DEFAULT NULL COMMENT '설비 위험 상태',
    alarm_hours         DOUBLE        NULL COMMENT '하루 누적 경보 시간',
    judged_hours        DOUBLE        NULL COMMENT '실제 판정에 사용된 시간',
    frozen_hours        DOUBLE        NULL COMMENT '센서 고정으로 판단된 시간',
    alarm_ratio         DOUBLE        NULL COMMENT '판정 시간 대비 경보 시간 비율',
    peak_score          DOUBLE        NULL COMMENT '최대 평활 이상 점수',
    alarm_threshold     DOUBLE        NULL COMMENT '이상 점수 판정 기준값',
    warning_minutes     INT UNSIGNED  NULL COMMENT '주의 분류 기준 시간(분)',
    danger_minutes      INT UNSIGNED  NULL COMMENT '위험 분류 기준 시간(분)',
    ai_explanation      TEXT          NULL COMMENT '생성형 AI 설비 설명',
    -- explanation_status 허용값: 'PENDING','SUCCESS','FAILED'
    explanation_status  VARCHAR(20)
                        NOT NULL DEFAULT 'PENDING' COMMENT 'AI 설명 생성 상태',
    -- error_code 허용값: 'CSV_INVALID','AI_UNAVAILABLE'
    error_code          VARCHAR(50)
                        NULL DEFAULT NULL COMMENT '호기별 분석 실행 오류 코드',
    error_message       TEXT          NULL COMMENT '호기별 분석 실행 오류 메시지',
    failed_file_id      BIGINT        NULL COMMENT '가장 최근 분석에 실패한 파일 ID',
    failed_upload_version INT         NULL COMMENT '가장 최근 분석 실패 당시 CSV 업로드 버전',
    -- failure_reason 허용값: 'sensor_frozen','insufficient_data'
    failure_reason      VARCHAR(50)
                        NULL DEFAULT NULL COMMENT 'FastAPI에서 반환한 판정 불가 사유',
    -- unanalyzed_reason 허용값: 'SENSOR_STUCK','INSUFFICIENT_DATA'
    unanalyzed_reason   VARCHAR(50)
                        NULL DEFAULT NULL COMMENT '백엔드 기준 미분석 사유',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '호기별 분석 관리 데이터 생성 시각',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (result_id),
    UNIQUE KEY uq_results_session_equipment (session_id, equipment_id),
    KEY idx_results_file (file_id),
    CONSTRAINT fk_results_session
        FOREIGN KEY (session_id)   REFERENCES analysis_sessions (session_id) ON DELETE CASCADE,
    CONSTRAINT fk_results_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipments (equipment_id),
    CONSTRAINT fk_results_file
        FOREIGN KEY (file_id)      REFERENCES uploaded_files (file_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='설비별 AI 분석 결과';

CREATE TABLE sensor_results (
    sensor_result_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '센서별 분석 결과 ID',
    result_id           BIGINT       NOT NULL COMMENT '설비 AI 분석 결과 ID',
    sensor_name         VARCHAR(100) NOT NULL COMMENT '센서명',
    -- ai_status 허용값: 'NORMAL','ANOMALY','UNANALYZED'
    ai_status           VARCHAR(20) NOT NULL COMMENT '센서별 하루 AI 판정 상태',
    ai_alarm_minutes    DOUBLE       NULL COMMENT '센서 임계값 초과 누적 시간(분)',
    -- ai_failure_reason 허용값: 'sensor_frozen','insufficient_data'
    ai_failure_reason   VARCHAR(50)
                        NULL DEFAULT NULL COMMENT '센서별 AI 판정 불가 사유',
    reviewed            BOOLEAN      NOT NULL DEFAULT FALSE COMMENT '현장 사용자 확인 완료 여부',
    reviewed_by         BIGINT       NULL COMMENT '확인 완료 처리 사용자 ID',
    reviewed_at         DATETIME     NULL COMMENT '확인 완료 시각',
    ai_explanation      TEXT         NULL COMMENT '생성형 AI 센서별 설명',
    -- explanation_status 허용값: 'PENDING','SUCCESS','FAILED'
    explanation_status  VARCHAR(20)
                        NOT NULL DEFAULT 'PENDING' COMMENT 'AI 설명 생성 상태',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '센서 분석 결과 생성 시각',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (sensor_result_id),
    UNIQUE KEY uq_sensor_results_result_sensor (result_id, sensor_name),
    CONSTRAINT fk_sensor_results_result
        FOREIGN KEY (result_id)   REFERENCES analysis_results (result_id) ON DELETE CASCADE,
    CONSTRAINT fk_sensor_results_reviewed_by
        FOREIGN KEY (reviewed_by) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='센서별 AI 분석 결과';

CREATE TABLE anomaly_scores (
    score_id       BIGINT      NOT NULL AUTO_INCREMENT COMMENT '이상 점수 ID',
    result_id      BIGINT      NOT NULL COMMENT 'AI 분석 결과 ID',
    scored_at      DATETIME(3) NOT NULL COMMENT 'AI 이상 점수 산출 기준 시각',
    anomaly_score  DOUBLE      NULL COMMENT '해당 시점의 이상 점수',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (score_id),
    UNIQUE KEY uq_scores_result_time (result_id, scored_at),
    CONSTRAINT fk_scores_result
        FOREIGN KEY (result_id) REFERENCES analysis_results (result_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='시점별 이상 점수';

CREATE TABLE anomaly_intervals (
    interval_id    BIGINT      NOT NULL AUTO_INCREMENT COMMENT '이상 구간 ID',
    result_id      BIGINT      NOT NULL COMMENT 'AI 분석 결과 ID',
    start_time     DATETIME(3) NOT NULL COMMENT '이상 구간 시작 시각',
    end_time       DATETIME(3) NOT NULL COMMENT '이상 구간 종료 시각',
    alarm_minutes  DOUBLE      NOT NULL COMMENT '구간 내 누적 경보 시간(분)',
    max_score      DOUBLE      NULL COMMENT '구간 내 최대 이상 점수',
    -- risk_level 허용값: 'NORMAL','WARNING','DANGER'
    risk_level     VARCHAR(20) NOT NULL COMMENT '이상 구간 위험 등급',
    sensors        JSON        NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '구간 내 이상 센서 및 센서별 경보 시간 목록',
    top_sensors    JSON        NOT NULL DEFAULT (JSON_ARRAY()) COMMENT '구간별 주요 기여 센서 및 기여도 목록',
    description    TEXT        NULL COMMENT '생성형 AI 이상 구간 설명',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (interval_id),
    KEY idx_intervals_result_time (result_id, start_time),
    CONSTRAINT fk_intervals_result
        FOREIGN KEY (result_id) REFERENCES analysis_results (result_id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='이상 발생 구간';
