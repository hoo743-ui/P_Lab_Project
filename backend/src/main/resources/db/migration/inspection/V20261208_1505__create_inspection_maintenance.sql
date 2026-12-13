-- V20261208_1505__create_inspection_maintenance.sql
-- 출처: P-Lab 최종 수정 DDL (2026-12-08). 변경: DROP 제거, BaseTimeEntity 컬럼(created_at·updated_at DATETIME(6)) 보강

CREATE TABLE inspection_requests (
    request_id    BIGINT   NOT NULL AUTO_INCREMENT COMMENT '점검 지시 ID',
    session_id    BIGINT   NOT NULL COMMENT '점검 지시 대상 분석 세션 ID',
    admin_id      BIGINT   NOT NULL COMMENT '점검을 지시한 관리자 ID',
    memo          TEXT     NULL COMMENT '관리자 공통 전달 메모(최대 1,000자, 앱에서 검증)',
    -- status 허용값: 'PENDING_CHECK','IN_PROGRESS','COMPLETED'
    status        VARCHAR(20)
                  NOT NULL DEFAULT 'PENDING_CHECK' COMMENT '점검 지시 전체 진행 상태',
    requested_at  DATETIME NOT NULL COMMENT '점검 지시 시각',
    closes_at     DATETIME NOT NULL COMMENT '정비 기록 접수 마감 시각(지시일 KST 다음 날 00:00)',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (request_id),
    UNIQUE KEY uq_requests_id_session (request_id, session_id),
    KEY idx_requests_session (session_id),
    CONSTRAINT fk_requests_session
        FOREIGN KEY (session_id) REFERENCES analysis_sessions (session_id),
    CONSTRAINT fk_requests_admin
        FOREIGN KEY (admin_id)   REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='관리자 점검 지시';

CREATE TABLE inspection_request_equipments (
    request_equipment_id BIGINT NOT NULL AUTO_INCREMENT COMMENT '점검 지시 대상 호기 ID',
    request_id           BIGINT NOT NULL COMMENT '점검 지시 ID',
    session_id           BIGINT NOT NULL COMMENT '분석 세션 ID',
    equipment_id         BIGINT NOT NULL COMMENT '점검 대상 설비 ID',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (request_equipment_id),
    UNIQUE KEY uq_request_equipment_session (session_id, equipment_id),
    UNIQUE KEY uq_request_equipment_id_request (request_equipment_id, request_id),
    CONSTRAINT fk_request_equipment_request_session
        FOREIGN KEY (request_id, session_id) REFERENCES inspection_requests (request_id, session_id),
    CONSTRAINT fk_request_equipment_session
        FOREIGN KEY (session_id) REFERENCES analysis_sessions (session_id),
    CONSTRAINT fk_request_equipment_equipment
        FOREIGN KEY (equipment_id) REFERENCES equipments (equipment_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='점검 지시 대상 호기';

CREATE TABLE inspection_items (
    item_id      BIGINT   NOT NULL AUTO_INCREMENT COMMENT '점검 대상 ID',
    request_id   BIGINT   NOT NULL COMMENT '점검 지시 ID',
    request_equipment_id BIGINT NOT NULL COMMENT '점검 지시 대상 호기 ID',
    judgment_id  BIGINT   NOT NULL COMMENT '점검 대상 센서 판정 ID',
    checked      BOOLEAN  NOT NULL DEFAULT FALSE COMMENT '현장 확인 여부',
    checked_by   BIGINT   NULL COMMENT '현장 확인 처리 사용자 ID',
    checked_at   DATETIME NULL COMMENT '현장 확인 시각',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '생성 시각 (BaseTimeEntity)',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '수정 시각 (BaseTimeEntity)',
    PRIMARY KEY (item_id),
    UNIQUE KEY uq_items_judgment (judgment_id),
    KEY idx_items_request (request_id),
    CONSTRAINT fk_items_request
        FOREIGN KEY (request_id)  REFERENCES inspection_requests (request_id),
    CONSTRAINT fk_items_request_equipment
        FOREIGN KEY (request_equipment_id, request_id) REFERENCES inspection_request_equipments (request_equipment_id, request_id),
    CONSTRAINT fk_items_judgment
        FOREIGN KEY (judgment_id) REFERENCES judgments (judgment_id),
    CONSTRAINT fk_items_checked_by
        FOREIGN KEY (checked_by)  REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='점검 대상 설비';

CREATE TABLE maintenance_records (
    record_id           BIGINT       NOT NULL AUTO_INCREMENT COMMENT '정비 기록 ID',
    item_id             BIGINT       NOT NULL COMMENT '점검 대상 항목 ID',
    user_id             BIGINT       NOT NULL COMMENT '최초 정비 기록 작성자 ID',
    maintenance_date    DATE         NOT NULL COMMENT '실제 정비 날짜',
    part_name           VARCHAR(100) NOT NULL COMMENT '정비 대상 부품명',
    action_description  TEXT         NOT NULL COMMENT '정비 조치 내용',
    -- status 허용값: 'SUBMITTED','CONFIRMED'
    status              VARCHAR(20)
                        NOT NULL DEFAULT 'SUBMITTED' COMMENT '정비 기록 상태',
    confirmed_by        BIGINT       NULL COMMENT '정비 기록 확정 관리자 ID',
    confirmed_at        DATETIME     NULL COMMENT '관리자 확정 시각',
    is_edited           BOOLEAN      NOT NULL DEFAULT FALSE COMMENT '정비 기록 내용 수정 여부',
    version             INT          NOT NULL DEFAULT 1 COMMENT '정비 기록 버전(동시 수정 방지)',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '최초 작성 시각',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '마지막 변경 시각',
    PRIMARY KEY (record_id),
    KEY idx_records_item (item_id),
    CONSTRAINT fk_records_item
        FOREIGN KEY (item_id)      REFERENCES inspection_items (item_id),
    CONSTRAINT fk_records_user
        FOREIGN KEY (user_id)      REFERENCES users (user_id),
    CONSTRAINT fk_records_confirmed_by
        FOREIGN KEY (confirmed_by) REFERENCES users (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='설비 정비 기록';
