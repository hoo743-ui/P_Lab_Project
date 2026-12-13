package com.plab.backend.inspection;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.inspection.InspectionRequestCreationLookup.JudgmentTarget;
import com.plab.backend.inspection.dto.CreateInspectionRequest;
import com.plab.backend.inspection.dto.CreateInspectionResponse;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "plab.inspection.create-enabled", havingValue = "true")
@RequiredArgsConstructor
public class InspectionRequestCreateService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Seoul");
    private static final String EQUIPMENT_UNIQUE = "uq_request_equipment_session";

    private final InspectionRequestRepository requests;
    private final InspectionRequestEquipmentRepository equipment;
    private final InspectionItemRepository items;
    private final InspectionRequestCreationLookup lookup;
    private final UserService userService;

    @Transactional
    public CreateInspectionResponse create(CreateInspectionRequest input, String email) {
        var admin = userService.me(email).user();
        if (admin.role() != User.Role.ADMIN) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
        var judgmentIds = input.judgmentIds();
        if (new HashSet<>(judgmentIds).size() != judgmentIds.size()) {
            throw new BusinessException(CommonErrorCode.INVALID_INPUT, "중복된 판정 ID를 선택할 수 없습니다");
        }
        long analysisId = input.analysisId();
        var analysis = lookup.findAnalysis(analysisId)
                .orElseThrow(() -> new BusinessException(InspectionRequestErrorCode.ANALYSIS_NOT_FOUND));
        if (!analysis.submitted()) {
            throw new BusinessException(InspectionRequestErrorCode.ANALYSIS_NOT_SUBMITTED);
        }

        var judgments = lookup.findJudgments(judgmentIds);
        List<JudgmentTarget> targets = new ArrayList<>(judgmentIds.size());
        for (long judgmentId : judgmentIds) {
            var target = judgments.get(judgmentId);
            if (target == null || target.decision() == null || target.sensor() == null || target.sensor().isBlank()) {
                throw new BusinessException(InspectionRequestErrorCode.JUDGMENT_NOT_FOUND);
            }
            if (target.analysisId() != analysisId) {
                throw new BusinessException(CommonErrorCode.INVALID_INPUT, "다른 분석의 판정을 선택할 수 없습니다");
            }
            targets.add(target);
        }
        // Use the same insert order when requests share more than one equipment.
        var equipmentIds = targets.stream().map(JudgmentTarget::equipmentId).distinct().sorted().toList();
        if (equipment.existsBySessionIdAndEquipmentIdIn(analysisId, equipmentIds)) {
            throw new BusinessException(InspectionRequestErrorCode.ALREADY_REQUESTED);
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant closesAt = now.atZone(BUSINESS_ZONE).toLocalDate().plusDays(1)
                .atStartOfDay(BUSINESS_ZONE).toInstant();
        var request = requests.save(new InspectionRequest(analysisId, admin.id(), input.memo(),
                LocalDateTime.ofInstant(now, ZoneOffset.UTC), LocalDateTime.ofInstant(closesAt, ZoneOffset.UTC)));

        var links = insertEquipment(request.getId(), analysisId, equipmentIds).stream()
                .collect(Collectors.toMap(InspectionRequestEquipment::getEquipmentId, Function.identity()));
        var responseItems = new ArrayList<CreateInspectionResponse.Item>(judgmentIds.size());
        for (int i = 0; i < judgmentIds.size(); i++) {
            long judgmentId = judgmentIds.get(i);
            var target = targets.get(i);
            var item = items.save(new InspectionItem(request.getId(), links.get(target.equipmentId()).getId(),
                    judgmentId));
            responseItems.add(new CreateInspectionResponse.Item(
                    item.getId(), judgmentId, target.equipmentId(), item.isChecked(), target.sensor()));
        }
        return new CreateInspectionResponse(request.getId(), analysisId, request.getStatus(), request.getMemo(),
                responseItems, now);
    }

    private List<InspectionRequestEquipment> insertEquipment(long requestId, long analysisId, List<Long> equipmentIds) {
        try {
            return equipment.saveAllAndFlush(equipmentIds.stream()
                    .map(id -> new InspectionRequestEquipment(requestId, analysisId, id)).toList());
        } catch (DataIntegrityViolationException exception) {
            if (isEquipmentUniqueViolation(exception)) {
                throw new BusinessException(InspectionRequestErrorCode.ALREADY_REQUESTED);
            }
            throw exception;
        }
    }

    private static boolean isEquipmentUniqueViolation(DataIntegrityViolationException exception) {
        for (Throwable cause = exception.getCause(); cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation && violation.getConstraintName() != null) {
                String name = violation.getConstraintName().toLowerCase(Locale.ROOT);
                if (violation.getErrorCode() == 1062) {
                    return name.equals(EQUIPMENT_UNIQUE) || name.equals("inspection_request_equipments." + EQUIPMENT_UNIQUE);
                }
                if ("23505".equals(violation.getSQLState())) {
                    return name.matches("(?:public\\.)?" + EQUIPMENT_UNIQUE + "(?:_index_[a-z0-9]+)?(?: on .*)?");
                }
            }
        }
        return false;
    }
}
