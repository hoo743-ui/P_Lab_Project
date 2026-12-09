package com.plab.backend.equipment;

import com.plab.backend.equipment.dto.EquipmentListResponse;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EquipmentService {

    private final EquipmentRepository equipmentRepository;

    @Transactional(readOnly = true)
    public EquipmentListResponse list(String keyword, int page, int size) {
        var pageable = PageRequest.of(page, size, Sort.by("id"));
        if (pageable.getOffset() > Integer.MAX_VALUE) {
            // JPA's offset is an int, but a requested page can be beyond that range.
            long total = equipmentRepository.findByKeyword(keyword, PageRequest.of(0, 1)).getTotalElements();
            return EquipmentListResponse.from(new PageImpl<>(List.of(), pageable, total));
        }
        return EquipmentListResponse.from(equipmentRepository.findByKeyword(keyword, pageable));
    }

    /** Returns the summaries of existing equipment keyed by ID. */
    @Transactional(readOnly = true)
    public Map<Long, EquipmentListResponse.Item> findSummariesByIds(Collection<Long> equipmentIds) {
        if (equipmentIds.isEmpty()) {
            return Map.of();
        }
        return equipmentRepository.findAllById(equipmentIds).stream()
                .map(equipment -> new EquipmentListResponse.Item(
                        equipment.getId(), equipment.getCode(), equipment.getName()))
                .collect(Collectors.toUnmodifiableMap(EquipmentListResponse.Item::equipmentId, Function.identity()));
    }
}
