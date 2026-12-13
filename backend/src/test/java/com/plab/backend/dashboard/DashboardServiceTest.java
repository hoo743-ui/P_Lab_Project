package com.plab.backend.dashboard;

import com.plab.backend.dashboard.dto.DashboardResponses.*;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DashboardServiceTest {
    private final DashboardRepository repo = mock(DashboardRepository.class);
    private final DashboardService service = new DashboardService(repo);
    private final LocalDate date = LocalDate.of(2026, 12, 8);

    @Test void noSubmittedAnalysisReturnsEmptyAdminDashboard() {
        var result = service.admin(date);
        assertNull(result.analysis());
        assertTrue(result.equipments().isEmpty());
        assertEquals(new MaintenanceCounts(0, 0), result.maintenance());
        verify(repo, never()).equipments(anyLong());
    }
    @Test void statisticsAddsEquipmentCounts() {
        when(repo.statistics(date, null)).thenReturn(List.of(
                new EquipmentStatistics(1, "A", "APU1", new Counts(1, 2, 3, 4, 5)),
                new EquipmentStatistics(2, "B", "APU2", new Counts(2, 3, 4, 5, 6))));
        assertEquals(new Counts(3, 5, 7, 9, 11), service.statistics(date, null).total());
    }
    @Test void fieldUsesSharedRequests() {
        when(repo.inspectionCounts()).thenReturn(new InspectionCounts(1, 2, 3));
        when(repo.maintenanceCounts(null, false)).thenReturn(new MaintenanceCounts(4, 5));
        var result = service.field(date);
        assertEquals(2, result.inspection().inProgress());
        assertEquals(4, result.maintenance().submitted());
        assertEquals(ReviewCounts.empty(), result.review());
        verify(repo, never()).reviewCounts(anyLong());
    }
    @Test void invalidAnalysisIdIsRejectedBeforeQuery() {
        assertThrows(com.plab.backend.global.exception.BusinessException.class,
                () -> service.statistics(date, 0L));
        verifyNoInteractions(repo);
    }
}

