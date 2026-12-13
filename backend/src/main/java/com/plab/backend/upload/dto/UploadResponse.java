
package com.plab.backend.upload.dto;

import com.plab.backend.upload.AnalysisSession;
import com.plab.backend.upload.UploadedFile;
import java.time.LocalDate;
import java.util.List;

public record UploadResponse(
    Long uploadId,
    LocalDate dataDate,
    String status,
    List<FileValidationResponse> files
) {

    public static UploadResponse from(
        AnalysisSession session,
        List<UploadedFile> files
    ) {
        return new UploadResponse(
            session.getId(),
            session.getDataDate(),
            session.getStatus().name(),
            files.stream()
                .map(FileValidationResponse::from)
                .toList()
        );
    }
}
