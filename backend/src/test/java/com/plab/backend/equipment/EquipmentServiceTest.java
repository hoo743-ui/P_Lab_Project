package com.plab.backend.equipment;

import static org.assertj.core.api.Assertions.assertThat;

import com.plab.backend.equipment.dto.EquipmentListResponse;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class EquipmentServiceTest {

    @Autowired
    private EquipmentService equipmentService;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void emptyIdsReturnAnEmptyMap() {
        assertThat(equipmentService.findSummariesByIds(List.of())).isEmpty();
    }

    @Test
    void returnsOnlyExistingEquipmentKeyedById() {
        long first = insertEquipment("LOOKUP-01", "Compressor");
        long second = insertEquipment("LOOKUP-02", "Pump");

        assertThat(equipmentService.findSummariesByIds(List.of(second, Long.MAX_VALUE, first, second)))
                .hasSize(2)
                .containsEntry(first, new EquipmentListResponse.Item(first, "LOOKUP-01", "Compressor"))
                .containsEntry(second, new EquipmentListResponse.Item(second, "LOOKUP-02", "Pump"));
    }

    private long insertEquipment(String code, String name) {
        jdbc.update("""
                INSERT INTO equipments (equipment_code, equipment_name, created_at, updated_at)
                VALUES (?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, code, name);
        return jdbc.queryForObject("SELECT equipment_id FROM equipments WHERE equipment_code = ?", Long.class, code);
    }
}
