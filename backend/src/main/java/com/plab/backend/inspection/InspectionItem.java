package com.plab.backend.inspection;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.Getter;

@Getter
@Entity
@Table(name = "inspection_items", uniqueConstraints = @UniqueConstraint(
        name = "uq_items_judgment", columnNames = "judgment_id"))
public class InspectionItem extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "item_id")
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "request_equipment_id", nullable = false)
    private Long requestEquipmentId;

    @Column(name = "judgment_id", nullable = false)
    private Long judgmentId;

    @Column(name = "checked", nullable = false)
    private boolean checked;

    @Column(name = "checked_by")
    private Long checkedById;

    @Column(name = "checked_at")
    private LocalDateTime checkedAt;

    protected InspectionItem() {
    }

    InspectionItem(long requestId, long requestEquipmentId, long judgmentId) {
        this.requestId = requestId;
        this.requestEquipmentId = requestEquipmentId;
        this.judgmentId = judgmentId;
    }

    void updateCheck(boolean checked, long actorId, LocalDateTime now) {
        this.checked = checked;
        this.checkedById = checked ? actorId : null;
        this.checkedAt = checked ? now : null;
    }
}
