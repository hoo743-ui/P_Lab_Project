package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import java.util.regex.Pattern;

final class MaintenanceRecordVersion {

    private static final Pattern VERSION_TAG = Pattern.compile("\"([1-9][0-9]*)\"");

    private MaintenanceRecordVersion() {
    }

    static int parseIfMatch(String ifMatch) {
        if (ifMatch != null) {
            var match = VERSION_TAG.matcher(ifMatch.strip());
            if (match.matches()) {
                try {
                    return Integer.parseInt(match.group(1));
                } catch (NumberFormatException ignored) {
                    // The version must fit the database's integer column.
                }
            }
        }
        throw new BusinessException(CommonErrorCode.INVALID_INPUT, "If-Match에 상세 조회의 ETag를 입력해 주세요");
    }
}
