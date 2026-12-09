
package com.plab.backend.upload.dto;

import java.util.List;

public record CsvPreviewResponse(
    Long fileId,
    List<String> columns,
    List<List<String>> rows
) {
}
