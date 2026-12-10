
package com.plab.backend.upload;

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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.Getter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Entity
@Table(
    name = "uploaded_files",
    uniqueConstraints = {
        @UniqueConstraint(
            name = "uq_files_session_equipment",
            columnNames = {"session_id", "equipment_id"}
        ),
        @UniqueConstraint(
            name = "uq_files_id_equipment",
            columnNames = {"file_id", "equipment_id"}
        )
    }
)
public class UploadedFile extends BaseTimeEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "file_id")
    private Long id;

    @Column(name = "session_id", nullable = false)
    private Long sessionId;

    @Column(name = "equipment_id", nullable = false)
    private Long equipmentId;

    @Column(name = "original_name", nullable = false, length = 255)
    private String originalName;

    @Column(name = "file_path", nullable = false, length = 1024)
    private String filePath;

    @Column(name = "file_size", nullable = false)
    private Long fileSize;

    @Column(name = "uploaded_by", nullable = false)
    private Long uploadedBy;

    @Column(name = "uploaded_at", nullable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "upload_version", nullable = false)
    private int uploadVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "validation_status", nullable = false, length = 20)
    private ValidationStatus validationStatus;

    @Column(name = "row_count")
    private Integer rowCount;

    @Column(name = "measurement_column_count")
    private Integer measurementColumnCount;

    @Column(name = "start_timestamp")
    private LocalDateTime startTimestamp;

    @Column(name = "end_timestamp")
    private LocalDateTime endTimestamp;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "validation_errors", nullable = false, columnDefinition = "JSON")
    private List<String> validationErrors = new ArrayList<>();

    protected UploadedFile() {
    }

    private UploadedFile(
        Long sessionId,
        Long equipmentId,
        String originalName,
        String filePath,
        Long fileSize,
        Long uploadedBy,
        LocalDateTime uploadedAt,
        ValidationStatus validationStatus
    ) {
        this.sessionId = sessionId;
        this.equipmentId = equipmentId;
        this.originalName = originalName;
        this.filePath = filePath;
        this.fileSize = fileSize;
        this.uploadedBy = uploadedBy;
        this.uploadedAt = uploadedAt;
        this.uploadVersion = 1;
        this.validationStatus = validationStatus;
    }

    public static UploadedFile create(
        Long sessionId,
        Long equipmentId,
        String originalName,
        String filePath,
        Long fileSize,
        Long uploadedBy,
        LocalDateTime uploadedAt,
        ValidationStatus validationStatus
    ) {
        return new UploadedFile(
            sessionId,
            equipmentId,
            originalName,
            filePath,
            fileSize,
            uploadedBy,
            uploadedAt,
            validationStatus
        );
    }

    public void recordValidationResult(
        ValidationStatus validationStatus,
        Integer rowCount,
        Integer measurementColumnCount,
        LocalDateTime startTimestamp,
        LocalDateTime endTimestamp,
        List<String> validationErrors
    ) {
        Objects.requireNonNull(validationStatus, "validationStatus");
        List<String> errors = List.copyOf(validationErrors);

        this.validationStatus = validationStatus;
        this.rowCount = rowCount;
        this.measurementColumnCount = measurementColumnCount;
        this.startTimestamp = startTimestamp;
        this.endTimestamp = endTimestamp;
        this.validationErrors = new ArrayList<>(errors);
    }
    public List<String> getValidationErrors() {
        return List.copyOf(validationErrors);
    }


    public void applyValidation(
        CsvValidator.ValidationResult result
    ) {
        this.validationStatus = result.valid()
            ? ValidationStatus.VALID
            : ValidationStatus.INVALID;

        this.rowCount = result.rowCount();
        this.measurementColumnCount =
            result.measurementColumnCount();

        this.startTimestamp = result.startTimestamp();
        this.endTimestamp = result.endTimestamp();

        this.validationErrors =
            new ArrayList<>(result.errors());
    }

    public void replaceFile(
        String originalName,
        String filePath,
        Long fileSize,
        Long uploadedBy,
        LocalDateTime uploadedAt
    ) {
        this.originalName = originalName;
        this.filePath = filePath;
        this.fileSize = fileSize;
        this.uploadedBy = uploadedBy;
        this.uploadedAt = uploadedAt;

        this.uploadVersion++;

        this.validationStatus = ValidationStatus.INVALID;
        this.rowCount = null;
        this.measurementColumnCount = null;
        this.startTimestamp = null;
        this.endTimestamp = null;
        this.validationErrors = new ArrayList<>();
    }

    public enum ValidationStatus {
        VALID,
        INVALID
    }
}
