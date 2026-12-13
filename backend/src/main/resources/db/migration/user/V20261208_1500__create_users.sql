-- V20261208_1500__create_users.sql
-- 출처: P-Lab 최종 수정 DDL (2026-12-08). 변경: DROP 제거, BaseTimeEntity 컬럼(created_at·updated_at DATETIME(6)) 보강

CREATE TABLE users (
    user_id     BIGINT       NOT NULL AUTO_INCREMENT COMMENT '사용자 ID',
    email       VARCHAR(255) NOT NULL COMMENT '이메일(로그인 식별자)',
    password    VARCHAR(255) NOT NULL COMMENT '해시 처리된 비밀번호',
    name        VARCHAR(50)  NOT NULL COMMENT '사용자 이름',
    -- role 허용값: 'USER','ADMIN'
    role        VARCHAR(20) NOT NULL COMMENT '사용자 권한',
    created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) COMMENT '계정 생성 시간',
    updated_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6) COMMENT '계정 수정 시간',
    PRIMARY KEY (user_id),
    UNIQUE KEY uq_users_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='사용자 및 관리자 정보';

-- 시연용 계정. 비밀번호는 BCrypt 해시만 저장한다 (실제 비밀번호는 팀 메신저로만 공유).
INSERT INTO users (email, password, name, role) VALUES
  ('user@example.com',  '$2a$10$RpXz.sLfaXujJtxjr7XLRed0KKS4WVficp6AAJKn2xqyFwmI4krTS', '현장 사용자', 'USER'),
  ('admin@example.com', '$2a$10$k6wHgfJt9DV3hZy3IrGzRODd.BLpBDqNIEO5QYV.ypCDB126fBVPW', '관리자',      'ADMIN');
