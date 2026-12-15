package com.plab.backend.dashboard.dto;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public final class DashboardResponses {
    private DashboardResponses() {}

    public record Session(Long analysisId, String status, boolean submitted,
                          @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd'T'HH:mm:ss'Z'") LocalDateTime submittedAt) {}
    public record InspectionCounts(long pendingCheck, long inProgress, long completed) {}
    public record MaintenanceCounts(long submitted, long confirmed) {}
    public record EquipmentResult(long equipmentId, String equipmentCode, String equipmentName,
                                  String status, String riskLevel, Double healthIndex) {}
    /** Review and human judgment are distinct. UNANALYZED sensors still require review. */
    public record ReviewCounts(long totalSensors, long reviewedSensors, long pendingReviews,
                               long pendingJudgments) {
        public static ReviewCounts empty() { return new ReviewCounts(0, 0, 0, 0); }
    }
    public record Field(LocalDate date, Session analysis, InspectionCounts inspection,
                        MaintenanceCounts maintenance, ReviewCounts review) {}
    public record Admin(LocalDate date, Session analysis, List<EquipmentResult> equipments,
                        MaintenanceCounts maintenance) {}
    public record Counts(long pending, long truePositive, long falsePositive,
                         long falseNegative, long trueNegative) {
        public Counts plus(Counts other) {
            return new Counts(pending + other.pending, truePositive + other.truePositive,
                    falsePositive + other.falsePositive, falseNegative + other.falseNegative,
                    trueNegative + other.trueNegative);
        }
    }
    public record EquipmentStatistics(long equipmentId, String equipmentCode,
                                      String equipmentName, Counts counts) {}
    public record Statistics(LocalDate date, Long analysisId, Counts total,
                             List<EquipmentStatistics> equipments) {}
}
