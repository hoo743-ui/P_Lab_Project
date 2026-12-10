package com.plab.backend.inspection;

import com.plab.backend.global.entity.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;

@Getter
@Entity
@Table(name = "inspection_request_equipments", uniqueConstraints = {
        @UniqueConstraint(name = "uq_request_equipment_session", columnNames = {"session_id", "equipment_id"}),
        @UniqueConstraint(name = "uq_request_equipment_id_request", columnNames = {"request_equipment_id", "request_id"})
})
public class InspectionRequestEquipment extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "request_equipment_id")
    private Long id;

    @Column(name = "request_id", nullable = false)
    private Long requestId;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    protected InspectionRequestEquipment() {
    }

    InspectionRequestEquipment(long requestId, long sessionId, long equipmentId) {
        this.requestId = requestId;
        this.sessionId = sessionId;
        this.equipmentId = equipmentId;
    }
}
