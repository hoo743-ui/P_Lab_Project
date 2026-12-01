package com.plab.backend.global.entity;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import java.time.LocalDateTime;
import lombok.Getter;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * 공용 파일. 모든 엔티티가 상속한다: {@code public class User extends BaseTimeEntity}
 * 시각은 UTC(서버·DB 모두 UTC)로 저장된다.
 *
 * 테이블 SQL에는 아래 두 컬럼을 반드시 넣는다.
 * <pre>
 *   created_at DATETIME(6) NOT NULL,
 *   updated_at DATETIME(6) NOT NULL
 * </pre>
 */
@Getter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseTimeEntity {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;
}
