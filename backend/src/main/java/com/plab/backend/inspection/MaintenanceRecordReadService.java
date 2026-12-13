package com.plab.backend.inspection;

import com.plab.backend.equipment.EquipmentService;
import com.plab.backend.equipment.dto.EquipmentListResponse;
import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.inspection.dto.MaintenanceRecordDetailResponse;
import com.plab.backend.inspection.dto.MaintenanceRecordListResponse;
import com.plab.backend.user.UserService;
import java.time.Instant;
import java.time.LocalDateTime;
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
@ConditionalOnProperty(name = "plab.maintenance.read-enabled", havingValue = "true")
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MaintenanceRecordReadService {

    private static final Sort RECORD_ORDER = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    private final MaintenanceRecordRepository records;
    private final InspectionItemRepository items;
    private final InspectionRequestEquipmentRepository links;
    private final EquipmentService equipmentService;
    private final UserService userService;
    private final MaintenanceRecordLookup lookup;

    public MaintenanceRecordListResponse list(MaintenanceRecord.Status status, Long requestId, Long equipmentId,
                                              int page, int size) {
        var pageable = PageRequest.of(page, size, RECORD_ORDER);
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            long total = records.findForList(status, requestId, equipmentId, PageRequest.of(0, 1)).getTotalElements();
            return new MaintenanceRecordListResponse(List.of(), page, size, total, false);
        }
        var result = records.findForList(status, requestId, equipmentId, pageable);
        if (result.isEmpty()) {
            return new MaintenanceRecordListResponse(List.of(), page, size, result.getTotalElements(), false);
        }
        var related = loadRelated(result.getContent());
        var summaries = result.getContent().stream().map(record -> {
            var item = require(related.items(), record.getItemId());
            var equipment = equipmentFor(item, related);
            return new MaintenanceRecordListResponse.Item(record.getId(), item.getRequestId(), item.getId(),
                    equipment.equipmentId(), equipment.equipmentCode(), equipment.equipmentName(),
                    record.getMaintenanceDate(), record.getPartName(), record.getActionDescription(),
                    require(related.authors(), record.getUserId()).name(), record.getStatus(),
                    record.isEdited(), record.getVersion(), require(related.sensors(), item.getJudgmentId()),
                    utc(record.getCreatedAt()));
        }).toList();
        return new MaintenanceRecordListResponse(summaries, page, size, result.getTotalElements(), result.hasNext());
    }

    public MaintenanceRecordDetailResponse detail(long recordId) {
        var record = records.findById(recordId)
                .orElseThrow(() -> new BusinessException(MaintenanceRecordErrorCode.RECORD_NOT_FOUND));
        var related = loadRelated(List.of(record));
        var item = require(related.items(), record.getItemId());
        var equipment = equipmentFor(item, related);
        var author = require(related.authors(), record.getUserId());
        return new MaintenanceRecordDetailResponse(recordId, item.getRequestId(), item.getId(),
                equipment.equipmentId(), equipment.equipmentCode(), equipment.equipmentName(),
                record.getMaintenanceDate(), record.getPartName(), record.getActionDescription(), record.getStatus(),
                new MaintenanceRecordDetailResponse.Author(author.id(), author.name()), utc(record.getConfirmedAt()),
                record.isEdited(), record.getVersion(), utc(record.getCreatedAt()), utc(record.getUpdatedAt()),
                require(related.sensors(), item.getJudgmentId()));
    }

    private Related loadRelated(List<MaintenanceRecord> found) {
        var foundItems = items.findAllById(found.stream().map(MaintenanceRecord::getItemId).distinct().toList());
        var foundLinks = links.findAllById(foundItems.stream().map(InspectionItem::getRequestEquipmentId)
                .distinct().toList());
        var equipment = equipmentService.findSummariesByIds(foundLinks.stream()
                .map(InspectionRequestEquipment::getEquipmentId).distinct().toList());
        var authors = userService.findNamesByIds(found.stream().map(MaintenanceRecord::getUserId).distinct().toList());
        var sensors = foundItems.stream().map(InspectionItem::getJudgmentId).distinct()
                .collect(Collectors.toMap(Function.identity(), this::sensor));
        return new Related(
                foundItems.stream().collect(Collectors.toMap(InspectionItem::getId, Function.identity())),
                foundLinks.stream().collect(Collectors.toMap(InspectionRequestEquipment::getId, Function.identity())),
                equipment, authors, sensors);
    }

    private String sensor(long judgmentId) {
        return lookup.findSensorKeyByJudgmentId(judgmentId).filter(key -> !key.isBlank())
                .orElseThrow(() -> new IllegalStateException("Missing sensor key for maintenance record"));
    }

    private static EquipmentListResponse.Item equipmentFor(InspectionItem item, Related related) {
        var link = require(related.links(), item.getRequestEquipmentId());
        return require(related.equipment(), link.getEquipmentId());
    }

    private static <T> T require(Map<Long, T> values, long id) {
        return Objects.requireNonNull(values.get(id), "Missing data for maintenance record");
    }

    private static Instant utc(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    private record Related(Map<Long, InspectionItem> items, Map<Long, InspectionRequestEquipment> links,
                           Map<Long, EquipmentListResponse.Item> equipment, Map<Long, UserService.UserName> authors,
                           Map<Long, String> sensors) {
    }
}
