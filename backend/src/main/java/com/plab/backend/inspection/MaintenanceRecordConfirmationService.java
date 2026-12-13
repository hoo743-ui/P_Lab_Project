package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.inspection.dto.MaintenanceRecordConfirmationResponse;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class MaintenanceRecordConfirmationService {

    private final MaintenanceRecordRepository records;
    private final UserService userService;

    @Transactional
    public MaintenanceRecordConfirmationResponse confirm(long recordId, int version, String actorEmail) {
        var actor = userService.me(actorEmail).user();
        if (actor.role() != User.Role.ADMIN) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        var record = records.findById(recordId)
                .orElseThrow(() -> new BusinessException(MaintenanceRecordErrorCode.RECORD_NOT_FOUND));
        if (record.getVersion() != version) {
            throw new BusinessException(MaintenanceRecordErrorCode.VERSION_CONFLICT);
        }
        if (record.getStatus() != MaintenanceRecord.Status.SUBMITTED) {
            throw new BusinessException(MaintenanceRecordErrorCode.INVALID_RECORD_STATUS);
        }
        record.confirm(actor.id(), LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS));
        try {
            records.flush();
        } catch (OptimisticLockingFailureException exception) {
            throw new BusinessException(MaintenanceRecordErrorCode.VERSION_CONFLICT);
        }
        return new MaintenanceRecordConfirmationResponse(record.getId(), record.getStatus(),
                new MaintenanceRecordConfirmationResponse.ConfirmedBy(actor.id(), actor.name()),
                record.getConfirmedAt().toInstant(ZoneOffset.UTC), record.getVersion());
    }
}
