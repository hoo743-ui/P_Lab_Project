package com.plab.backend.inspection;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class InspectionAssignmentServiceTest {

    private static final long ANALYSIS = 31_001;
    private static final long OTHER_ANALYSIS = 31_002;
    private static final long EQUIPMENT = 32_001;
    private static final long OTHER_EQUIPMENT = 32_002;
    private static final long SELECTED = 33_001;
    private static final long UNSELECTED = 33_002;
    private static final long OTHER_ANALYSIS_JUDGMENT = 33_003;
    private static final LocalDateTime REQUESTED_AT = LocalDateTime.of(2026, 12, 9, 4, 0);

    @Autowired
    private InspectionAssignmentService service;

    @Autowired
    private InspectionRequestRepository requests;

    @Autowired
    private InspectionRequestEquipmentRepository equipment;

    @Autowired
    private InspectionItemRepository items;

    @Test
    void separatesSelectedJudgmentsFromLockedEquipmentWithinEachAnalysis() {
        assign(ANALYSIS, EQUIPMENT, SELECTED, true);
        assign(OTHER_ANALYSIS, EQUIPMENT, OTHER_ANALYSIS_JUDGMENT, false);
        assign(OTHER_ANALYSIS, OTHER_EQUIPMENT, UNSELECTED, false);

        var judgmentIds = Set.of(SELECTED, UNSELECTED, OTHER_ANALYSIS_JUDGMENT);
        var equipmentIds = Set.of(EQUIPMENT, OTHER_EQUIPMENT);
        var primary = service.findInspectionState(ANALYSIS, judgmentIds, equipmentIds);
        assertThat(primary.requestedJudgmentIds()).containsExactly(SELECTED);
        assertThat(primary.lockedEquipmentIds()).containsExactly(EQUIPMENT);

        var other = service.findInspectionState(OTHER_ANALYSIS, judgmentIds, equipmentIds);
        assertThat(other.requestedJudgmentIds()).containsExactlyInAnyOrder(UNSELECTED, OTHER_ANALYSIS_JUDGMENT);
        assertThat(other.lockedEquipmentIds()).containsExactlyInAnyOrder(EQUIPMENT, OTHER_EQUIPMENT);
    }

    @Test
    void filtersEachCollectionIndependentlyAndReturnsEmptySetsWhenNothingMatches() {
        assign(ANALYSIS, EQUIPMENT, SELECTED, false);

        var equipmentOnly = service.findInspectionState(ANALYSIS, Set.of(), Set.of(EQUIPMENT));
        assertThat(equipmentOnly.requestedJudgmentIds()).isEmpty();
        assertThat(equipmentOnly.lockedEquipmentIds()).containsExactly(EQUIPMENT);

        var judgmentOnly = service.findInspectionState(ANALYSIS, Set.of(SELECTED), Set.of());
        assertThat(judgmentOnly.requestedJudgmentIds()).containsExactly(SELECTED);
        assertThat(judgmentOnly.lockedEquipmentIds()).isEmpty();

        assertThat(service.findInspectionState(OTHER_ANALYSIS, Set.of(SELECTED), Set.of(EQUIPMENT)))
                .isEqualTo(new InspectionAssignmentService.InspectionState(Set.of(), Set.of()));
    }

    private void assign(long analysis, long equipmentId, long judgmentId, boolean closed) {
        var request = requests.save(new InspectionRequest(analysis, 34_001, null,
                REQUESTED_AT, REQUESTED_AT.plusHours(11)));
        if (closed) {
            // Completed requests keep their assignment history.
            requests.flush();
            var query = entityManager.createNativeQuery("""
                    UPDATE inspection_requests SET status = 'COMPLETED' WHERE request_id = :id
                    """);
            query.setParameter("id", request.getId()).executeUpdate();
        }
        var link = equipment.save(new InspectionRequestEquipment(request.getId(), analysis, equipmentId));
        items.saveAndFlush(new InspectionItem(request.getId(), link.getId(), judgmentId));
    }

    @Autowired
    private jakarta.persistence.EntityManager entityManager;
}
