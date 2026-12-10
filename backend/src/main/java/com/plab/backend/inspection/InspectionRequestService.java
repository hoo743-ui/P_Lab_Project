package com.plab.backend.inspection;

import com.plab.backend.equipment.EquipmentService;
import com.plab.backend.equipment.dto.EquipmentListResponse;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.inspection.InspectionRequestLookup.JudgmentContext;
import com.plab.backend.inspection.dto.InspectionRequestDetailResponse;
import com.plab.backend.inspection.dto.InspectionRequestListResponse;
import com.plab.backend.user.UserService;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@ConditionalOnProperty(name = "plab.inspection.read-enabled", havingValue = "true")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class InspectionRequestService {

    private static final Sort REQUEST_ORDER = Sort.by(Sort.Direction.DESC, "requestedAt", "id");

    private final InspectionRequestRepository requests;
    private final InspectionRequestEquipmentRepository requestEquipment;
    private final InspectionItemRepository items;
    private final MaintenanceRecordRepository maintenanceRecords;
    private final UserService userService;
    private final EquipmentService equipmentService;
    private final InspectionRequestLookup lookup;

    public InspectionRequestListResponse list(InspectionRequest.Status status, int page, int size) {
        var pageable = PageRequest.of(page, size, REQUEST_ORDER);
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            long total = status == null ? requests.count() : requests.countByStatus(status);
            return new InspectionRequestListResponse(List.of(), page, size, total, false);
        }

        var results = status == null ? requests.findAll(pageable) : requests.findByStatus(status, pageable);
        if (results.isEmpty()) {
            return new InspectionRequestListResponse(List.of(), page, size, results.getTotalElements(), false);
        }

        var related = loadRelated(results.getContent());
        var summaries = results.getContent().stream().map(request -> {
            var links = related.equipmentByRequest().getOrDefault(request.getId(), List.of());
            var requestItems = related.itemsByRequest().getOrDefault(request.getId(), List.of());
            var equipmentCodes = links.stream()
                    .map(link -> require(related.equipment(), link.getEquipmentId()).equipmentCode()).toList();
            var sensors = requestItems.stream()
                    .map(item -> judgmentContext(request, item, related).sensor()).toList();
            return new InspectionRequestListResponse.Item(request.getId(), request.getStatus(), request.getMemo(),
                    require(related.admins(), request.getAdminId()).name(), equipmentCodes, requestItems.size(),
                    checkedCount(requestItems), request.getRequestedAt().toInstant(ZoneOffset.UTC), sensors);
        }).toList();
        return new InspectionRequestListResponse(summaries, page, size, results.getTotalElements(), results.hasNext());
    }

    public InspectionRequestDetailResponse detail(long requestId, boolean fieldUser) {
        var request = requests.findById(requestId)
                .orElseThrow(() -> new BusinessException(InspectionRequestErrorCode.NOT_FOUND));
        var related = loadRelated(List.of(request));
        var requestItems = related.itemsByRequest().getOrDefault(requestId, List.of());
        var records = requestItems.isEmpty() ? Map.<Long, List<Long>>of()
                : maintenanceRecords.findByItemIdInOrderByIdAsc(requestItems.stream().map(InspectionItem::getId).toList())
                        .stream().collect(Collectors.groupingBy(MaintenanceRecord::getItemId,
                                Collectors.mapping(MaintenanceRecord::getId, Collectors.toList())));
        Instant closesAt = request.getClosesAt().toInstant(ZoneOffset.UTC);
        boolean canWrite = fieldUser && request.getStatus() != InspectionRequest.Status.COMPLETED
                && Instant.now().isBefore(closesAt);
        var details = requestItems.stream().map(item -> {
            var context = judgmentContext(request, item, related);
            var equipment = require(related.equipment(), context.equipmentId());
            return new InspectionRequestDetailResponse.Item(item.getId(), item.getJudgmentId(), equipment.equipmentId(),
                    equipment.equipmentCode(), equipment.equipmentName(), context.healthScore(), context.condition(),
                    item.isChecked(), item.getCheckedAt() == null ? null : item.getCheckedAt().toInstant(ZoneOffset.UTC),
                    records.getOrDefault(item.getId(), List.of()), canWrite && item.isChecked(), context.sensor());
        }).toList();
        var admin = require(related.admins(), request.getAdminId());
        return new InspectionRequestDetailResponse(requestId, request.getSessionId(), request.getStatus(),
                request.getMemo(), new InspectionRequestDetailResponse.RequestedBy(admin.id(), admin.name()),
                details, checkedCount(requestItems), details.size(), request.getRequestedAt().toInstant(ZoneOffset.UTC),
                closesAt);
    }

    private Related loadRelated(List<InspectionRequest> page) {
        var ids = page.stream().map(InspectionRequest::getId).toList();
        var links = requestEquipment.findByRequestIdInOrderByIdAsc(ids);
        var requestItems = items.findByRequestIdInOrderByIdAsc(ids);
        var judgmentIds = requestItems.stream().map(InspectionItem::getJudgmentId).distinct().toList();
        var contexts = judgmentIds.isEmpty() ? Map.<Long, JudgmentContext>of() : lookup.findByJudgmentIds(judgmentIds);
        return new Related(
                links.stream().collect(Collectors.groupingBy(InspectionRequestEquipment::getRequestId)),
                links.stream().collect(Collectors.toMap(InspectionRequestEquipment::getId, Function.identity())),
                requestItems.stream().collect(Collectors.groupingBy(InspectionItem::getRequestId)),
                userService.findNamesByIds(page.stream().map(InspectionRequest::getAdminId).distinct().toList()),
                equipmentService.findSummariesByIds(links.stream().map(InspectionRequestEquipment::getEquipmentId)
                        .distinct().toList()),
                contexts);
    }

    private static JudgmentContext judgmentContext(InspectionRequest request, InspectionItem item, Related related) {
        var link = require(related.equipmentLinks(), item.getRequestEquipmentId());
        var context = require(related.contexts(), item.getJudgmentId());
        if (context.analysisId() != request.getSessionId() || context.equipmentId() != link.getEquipmentId()) {
            throw new IllegalStateException("Stored judgment does not match the inspection target");
        }
        return context;
    }

    private static long checkedCount(List<InspectionItem> requestItems) {
        return requestItems.stream().filter(InspectionItem::isChecked).count();
    }

    private static <T> T require(Map<Long, T> values, long id) {
        return Objects.requireNonNull(values.get(id), "Missing data for an inspection request");
    }

    private record Related(
            Map<Long, List<InspectionRequestEquipment>> equipmentByRequest,
            Map<Long, InspectionRequestEquipment> equipmentLinks,
            Map<Long, List<InspectionItem>> itemsByRequest,
            Map<Long, UserService.UserName> admins,
            Map<Long, EquipmentListResponse.Item> equipment,
            Map<Long, JudgmentContext> contexts
    ) {
    }
}
