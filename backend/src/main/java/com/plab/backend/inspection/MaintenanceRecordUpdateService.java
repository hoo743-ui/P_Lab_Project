package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.inspection.dto.UpdateMaintenanceRecordRequest;
import com.plab.backend.inspection.dto.UpdateMaintenanceRecordResponse;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MaintenanceRecordUpdateService {

    private final MaintenanceRecordRepository records;
    private final UserService userService;

    @Transactional
    public UpdateMaintenanceRecordResponse update(long recordId, int version, UpdateMaintenanceRecordRequest request,
                                                  String actorEmail) {
        if (userService.me(actorEmail).user().role() != User.Role.ADMIN) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        var record = records.findById(recordId)
                .orElseThrow(() -> new BusinessException(MaintenanceRecordErrorCode.RECORD_NOT_FOUND));
        if (record.getVersion() != version) {
            throw new BusinessException(MaintenanceRecordErrorCode.VERSION_CONFLICT);
        }
        if (record.getStatus() != MaintenanceRecord.Status.SUBMITTED
                && record.getStatus() != MaintenanceRecord.Status.CONFIRMED) {
            throw new BusinessException(MaintenanceRecordErrorCode.RECORD_NOT_EDITABLE);
        }

        record.updateContent(request.maintenanceDate(), request.partName(), request.actionDescription());
        try {
            records.flush();
        } catch (OptimisticLockingFailureException exception) {
            throw new BusinessException(MaintenanceRecordErrorCode.VERSION_CONFLICT);
        }
        return new UpdateMaintenanceRecordResponse(record.getId(), record.getStatus(), record.isEdited(),
                record.getVersion(), record.getUpdatedAt().toInstant(ZoneOffset.UTC));
    }
}
