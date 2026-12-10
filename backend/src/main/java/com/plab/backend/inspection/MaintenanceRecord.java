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
import jakarta.persistence.Version;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import lombok.Getter;

@Getter
@Entity
@Table(name = "maintenance_records")
public class MaintenanceRecord extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "record_id")
    private Long id;

    @Column(name = "item_id", nullable = false)
    private Long itemId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "maintenance_date", nullable = false)
    private LocalDate maintenanceDate;

    @Column(name = "part_name", nullable = false, length = 100)
    private String partName;

    @Column(name = "action_description", nullable = false, columnDefinition = "TEXT")
    private String actionDescription;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private Status status = Status.SUBMITTED;

    @Column(name = "confirmed_by")
    private Long confirmedById;

    @Column(name = "confirmed_at")
    private LocalDateTime confirmedAt;

    @Column(name = "is_edited", nullable = false)
    private boolean edited;

    @Version
    @Column(name = "version", nullable = false)
    private int version = 1;

    protected MaintenanceRecord() {
    }

    MaintenanceRecord(long itemId, long userId, LocalDate maintenanceDate, String partName, String actionDescription) {
        this.itemId = itemId;
        this.userId = userId;
        this.maintenanceDate = maintenanceDate;
        this.partName = partName;
        this.actionDescription = actionDescription;
    }

    void updateContent(LocalDate date, String part, String action) {
        LocalDate nextDate = date == null ? maintenanceDate : date;
        String nextPart = part == null ? partName : part;
        String nextAction = action == null ? actionDescription : action;
        if (!Objects.equals(maintenanceDate, nextDate) || !Objects.equals(partName, nextPart)
                || !Objects.equals(actionDescription, nextAction)) {
            maintenanceDate = nextDate;
            partName = nextPart;
            actionDescription = nextAction;
            edited = true;
        }
    }

    void confirm(long adminId, LocalDateTime now) {
        status = Status.CONFIRMED;
        confirmedById = adminId;
        confirmedAt = now;
    }

    public enum Status {
        SUBMITTED,
        CONFIRMED
    }
}
