-- V20261208_1501__create_equipments.sql
-- 출처: P-Lab 최종 수정 DDL (2026-12-08). 변경: DROP 제거, BaseTimeEntity 컬럼(created_at·updated_at DATETIME(6)) 보강

CREATE TABLE equipments (
    equipment_id    BIGINT       NOT NULL AUTO_INCREMENT COMMENT '설비 ID',
    equipment_code  VARCHAR(50)  NOT NULL COMMENT '설비 식별 코드(CSV 매칭 기준)',
    equipment_name  VARCHAR(100) NOT NULL COMMENT '설비명',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '설비 등록 시간',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '설비 정보 수정 시간',
    PRIMARY KEY (equipment_id),
    UNIQUE KEY uq_equipments_code (equipment_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='설비 기본 정보';

CREATE TABLE sensor_baselines (
    baseline_id   BIGINT       NOT NULL AUTO_INCREMENT COMMENT '기준값 ID',
    equipment_id  BIGINT       NOT NULL COMMENT '설비 ID',
    sensor_name   VARCHAR(100) NOT NULL COMMENT '센서명',
    min_value     DOUBLE       NULL COMMENT '정상 범위 최솟값',
    max_value     DOUBLE       NULL COMMENT '정상 범위 최댓값',
    unit          VARCHAR(20)  NULL COMMENT '센서 측정 단위',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '기준값 수정 시각',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    PRIMARY KEY (baseline_id),
    UNIQUE KEY uq_baseline_equipment_sensor (equipment_id, sensor_name),
    CONSTRAINT fk_baseline_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipments (equipment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='센서별 기준값';
