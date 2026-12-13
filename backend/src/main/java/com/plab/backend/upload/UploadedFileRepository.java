
package com.plab.backend.upload;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UploadedFileRepository
    extends JpaRepository<UploadedFile, Long> {

    List<UploadedFile> findAllBySessionId(Long sessionId);

    Optional<UploadedFile> findBySessionIdAndEquipmentId(
        Long sessionId, Long equipmentId
    );

    Optional<UploadedFile> findByIdAndSessionId(
        Long id, Long sessionId
    );

    long countBySessionIdAndValidationStatus(
        Long sessionId,
        UploadedFile.ValidationStatus validationStatus
    );
}
