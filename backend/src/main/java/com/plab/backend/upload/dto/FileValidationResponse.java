
package com.plab.backend.upload.dto;

import com.plab.backend.upload.UploadedFile;
import java.time.LocalDateTime;
import java.util.List;

public record FileValidationResponse(
    Long fileId,
    Long equipmentId,
    String originalName,
    Long fileSize,
    int uploadVersion,
    String validationStatus,
    Integer rowCount,
    Integer measurementColumnCount,
    LocalDateTime startTimestamp,
    LocalDateTime endTimestamp,
    List<String> validationErrors
) {

    public static FileValidationResponse from(UploadedFile file) {
        return new FileValidationResponse(
            file.getId(),
            file.getEquipmentId(),
            file.getOriginalName(),
            file.getFileSize(),
            file.getUploadVersion(),
            file.getValidationStatus().name(),
            file.getRowCount(),
            file.getMeasurementColumnCount(),
            file.getStartTimestamp(),
            file.getEndTimestamp(),
            List.copyOf(file.getValidationErrors())
        );
    }
}
