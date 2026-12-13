-- V20261208_1504__create_judgments.sql
-- 출처: P-Lab 최종 수정 DDL (2026-12-08). 변경: DROP 제거, BaseTimeEntity 컬럼(created_at·updated_at DATETIME(6)) 보강

CREATE TABLE judgments (
    judgment_id       BIGINT      NOT NULL AUTO_INCREMENT COMMENT '판정 ID',
    sensor_result_id  BIGINT      NOT NULL COMMENT '판정 대상 센서 분석 결과 ID',
    judged_by         BIGINT      NOT NULL COMMENT '최종 판정 사용자 ID',
    -- judgment 허용값: 'ACTUAL_ANOMALY','NORMAL'
    judgment          VARCHAR(20) NOT NULL COMMENT '최종 사람 판정값',
    judged_at         DATETIME    NOT NULL COMMENT '최종 판정 시각',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (judgment_id),
    UNIQUE KEY uq_judgments_sensor_result (sensor_result_id),
    CONSTRAINT fk_judgments_sensor_result
        FOREIGN KEY (sensor_result_id) REFERENCES sensor_results (sensor_result_id) ON DELETE CASCADE,
    CONSTRAINT fk_judgments_judged_by
        FOREIGN KEY (judged_by)        REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='사용자 및 관리자 판정';

CREATE TABLE judgment_histories (
    history_id         BIGINT   NOT NULL AUTO_INCREMENT COMMENT '판정 변경 이력 ID',
    judgment_id        BIGINT   NOT NULL COMMENT '판정 ID',
    changed_by         BIGINT   NOT NULL COMMENT '판정을 생성하거나 변경한 사용자 ID',
    -- previous_judgment 허용값: 'ACTUAL_ANOMALY','NORMAL'
    previous_judgment  VARCHAR(20) NULL DEFAULT NULL COMMENT '변경 이전 판정값',
    -- new_judgment 허용값: 'ACTUAL_ANOMALY','NORMAL'
    new_judgment       VARCHAR(20) NOT NULL COMMENT '변경 이후 판정값',
    changed_at         DATETIME NOT NULL COMMENT '판정 생성 또는 변경 시각',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (history_id),
    KEY idx_histories_judgment_time (judgment_id, changed_at),
    CONSTRAINT fk_histories_judgment
        FOREIGN KEY (judgment_id) REFERENCES judgments (judgment_id) ON DELETE CASCADE,
    CONSTRAINT fk_histories_changed_by
        FOREIGN KEY (changed_by)  REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='판정 변경 이력';
