package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.inspection.dto.CheckInspectionItemResponse;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "plab.inspection.check-enabled", havingValue = "true")
@RequiredArgsConstructor
public class InspectionItemCheckService {

    private final InspectionRequestRepository requests;
    private final InspectionItemRepository items;
    private final InspectionRequestEquipmentRepository equipment;
    private final MaintenanceRecordRepository records;
    private final UserService userService;
    private final InspectionRequestLookup lookup;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CheckInspectionItemResponse save(long requestId, long itemId, boolean checked, String actorEmail) {
        var actor = userService.me(actorEmail).user();
        if (actor.role() != User.Role.USER) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        var request = requests.findForUpdateById(requestId)
                .orElseThrow(() -> new BusinessException(InspectionRequestErrorCode.ITEM_NOT_FOUND));
        var item = items.findByIdAndRequestId(itemId, requestId)
                .orElseThrow(() -> new BusinessException(InspectionRequestErrorCode.ITEM_NOT_FOUND));

        var now = LocalDateTime.now(ZoneOffset.UTC);
        if (request.getStatus() == InspectionRequest.Status.COMPLETED || !now.isBefore(request.getClosesAt())) {
            throw new BusinessException(InspectionRequestErrorCode.REQUEST_COMPLETED);
        }
        if (!checked && item.isChecked() && records.existsByItemId(itemId)) {
            throw new BusinessException(InspectionRequestErrorCode.CHECK_LOCKED);
        }

        String sensor = sensorKey(request, item);
        if (item.isChecked() != checked) {
            item.updateCheck(checked, actor.id(), now.truncatedTo(ChronoUnit.SECONDS));
        }
        long checkedCount = items.countByRequestIdAndCheckedTrue(requestId);
        request.updateCheckStatus(checkedCount);

        var checkedBy = checked ? checkedBy(item, actor.id(), actor.name()) : null;
        return new CheckInspectionItemResponse(requestId, itemId, checked,
                checked ? item.getCheckedAt().toInstant(ZoneOffset.UTC) : null, checkedBy, request.getStatus(),
                checkedCount, items.countByRequestId(requestId), checked, sensor);
    }

    private String sensorKey(InspectionRequest request, InspectionItem item) {
        var context = lookup.findByJudgmentIds(List.of(item.getJudgmentId())).get(item.getJudgmentId());
        var link = equipment.findById(item.getRequestEquipmentId()).orElseThrow(
                () -> new IllegalStateException("Missing equipment for inspection item"));
        if (context == null || context.sensor() == null || context.sensor().isBlank()
                || context.analysisId() != request.getSessionId() || context.equipmentId() != link.getEquipmentId()
                || !link.getRequestId().equals(request.getId()) || !link.getSessionId().equals(request.getSessionId())) {
            throw new IllegalStateException("Stored judgment does not match the inspection item");
        }
        return context.sensor();
    }

    private CheckInspectionItemResponse.CheckedBy checkedBy(InspectionItem item, long actorId, String actorName) {
        long checkerId = item.getCheckedById();
        if (checkerId == actorId) {
            return new CheckInspectionItemResponse.CheckedBy(actorId, actorName);
        }
        var checker = userService.findNamesByIds(List.of(checkerId)).get(checkerId);
        if (checker == null) {
            throw new IllegalStateException("Missing inspection checker");
        }
        return new CheckInspectionItemResponse.CheckedBy(checker.id(), checker.name());
    }
}
