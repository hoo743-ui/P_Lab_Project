package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.inspection.dto.CreateMaintenanceRecordRequest;
import com.plab.backend.inspection.dto.CreateMaintenanceRecordResponse;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "plab.maintenance.create-enabled", havingValue = "true")
@RequiredArgsConstructor
public class MaintenanceRecordCreateService {

    private final InspectionItemRepository items;
    private final InspectionRequestRepository requests;
    private final InspectionRequestEquipmentRepository equipment;
    private final MaintenanceRecordRepository records;
    private final MaintenanceRecordLookup lookup;
    private final UserService userService;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CreateMaintenanceRecordResponse create(CreateMaintenanceRecordRequest input, String actorEmail) {
        var actor = userService.me(actorEmail).user();
        if (actor.role() != User.Role.USER) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        long itemId = input.inspectionItemId();
        // Read only the ID before taking the shared request lock; reload the item afterwards.
        long requestId = items.findRequestIdById(itemId)
                .orElseThrow(() -> new BusinessException(MaintenanceRecordErrorCode.ITEM_NOT_FOUND));
        var request = requests.findForUpdateById(requestId)
                .orElseThrow(() -> new BusinessException(MaintenanceRecordErrorCode.ITEM_NOT_FOUND));
        var item = items.findByIdAndRequestId(itemId, requestId)
                .orElseThrow(() -> new BusinessException(MaintenanceRecordErrorCode.ITEM_NOT_FOUND));

        if (request.getStatus() == InspectionRequest.Status.COMPLETED
                || !LocalDateTime.now(ZoneOffset.UTC).isBefore(request.getClosesAt())) {
            throw new BusinessException(MaintenanceRecordErrorCode.REQUEST_COMPLETED);
        }
        if (!item.isChecked()) {
            throw new BusinessException(MaintenanceRecordErrorCode.CHECK_INCOMPLETE);
        }

        var link = equipment.findById(item.getRequestEquipmentId())
                .orElseThrow(() -> new IllegalStateException("Missing equipment for inspection item"));
        String sensor = lookup.findSensorKeyByJudgmentId(item.getJudgmentId()).filter(key -> !key.isBlank())
                .orElseThrow(() -> new IllegalStateException("Missing sensor key for inspection item"));
        var saved = records.save(new MaintenanceRecord(itemId, actor.id(), input.maintenanceDate(),
                input.partName(), input.actionDescription()));
        return new CreateMaintenanceRecordResponse(saved.getId(), requestId, itemId, link.getEquipmentId(),
                saved.getStatus(), saved.getVersion(), saved.getCreatedAt().toInstant(ZoneOffset.UTC), sensor);
    }
}
