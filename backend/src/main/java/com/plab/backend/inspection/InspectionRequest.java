package com.plab.backend.inspection;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
@Entity
@Table(name = "inspection_requests", uniqueConstraints = @UniqueConstraint(
        name = "uq_requests_id_session", columnNames = {"request_id", "session_id"}))
public class InspectionRequest extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_id")
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "admin_id", nullable = false)
    private Long adminId;

    @Column(name = "memo", columnDefinition = "TEXT")
    private String memo;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status = Status.PENDING_CHECK;

    @Column(name = "requested_at", nullable = false)
    private LocalDateTime requestedAt;

    @Column(name = "closes_at", nullable = false)
    private LocalDateTime closesAt;

    protected InspectionRequest() {
    }

    InspectionRequest(long sessionId, long adminId, String memo, LocalDateTime requestedAt, LocalDateTime closesAt) {
        this.sessionId = sessionId;
        this.adminId = adminId;
        this.memo = memo;
        this.requestedAt = requestedAt;
        this.closesAt = closesAt;
    }

    void updateCheckStatus(long checkedItems) {
        this.status = checkedItems == 0 ? Status.PENDING_CHECK : Status.IN_PROGRESS;
    }

    public enum Status {
        PENDING_CHECK,
        IN_PROGRESS,
        COMPLETED
    }
}
