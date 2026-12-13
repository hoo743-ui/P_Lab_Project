package com.plab.backend.equipment.dto;

import com.plab.backend.equipment.Equipment;
import java.util.List;
import org.springframework.data.domain.Page;

public record EquipmentListResponse(
        List<Item> content, int page, int size, long totalElements, int totalPages, boolean hasNext
) {
    public static EquipmentListResponse from(Page<Equipment> page) {
        return new EquipmentListResponse(
                page.map(equipment -> new Item(equipment.getId(), equipment.getCode(), equipment.getName())).getContent(),
                page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages(), page.hasNext());
    }

    public record Item(Long equipmentId, String equipmentCode, String equipmentName) {
    }
}
