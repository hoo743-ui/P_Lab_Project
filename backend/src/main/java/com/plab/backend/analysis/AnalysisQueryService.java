package com.plab.backend.analysis;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;


import com.plab.backend.analysis.dto.AnalysisStatusResponse;
import com.plab.backend.equipment.Equipment;
import com.plab.backend.equipment.EquipmentRepository;
import com.plab.backend.upload.AnalysisSession;
import com.plab.backend.upload.AnalysisSessionRepository;
import com.plab.backend.upload.UploadedFile;
import com.plab.backend.upload.UploadedFileRepository;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.plab.backend.analysis.dto.AnalysisDetailResponse;
import com.plab.backend.analysis.dto.EquipmentAnalysisResponse;
import com.plab.backend.analysis.dto.SensorSeriesResponse;
import com.plab.backend.upload.CsvStorageService;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import com.plab.backend.analysis.dto.JudgmentReportResponse;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AnalysisQueryService {

    private final AnalysisSessionRepository sessionRepository;
    private final AnalysisResultRepository resultRepository;
    private final UploadedFileRepository uploadedFileRepository;
    private final AnalysisService analysisService;
    private final SensorResultRepository sensorResultRepository;
    private final AnomalyIntervalRepository anomalyIntervalRepository;
    private final AnomalyScoreRepository anomalyScoreRepository;
    private final CsvStorageService csvStorageService;
    private final EquipmentRepository equipmentRepository;

    // 분석 진행 상태 조회
    public AnalysisStatusResponse getStatus(Long sessionId) {

        AnalysisSession session = findSession(sessionId);

        List<AnalysisResult> results =
            resultRepository
                .findAllBySessionIdOrderByEquipmentIdAsc(
                    sessionId
                );

        int totalCount = results.size();

        int completedCount = 0;
        int failedCount = 0;

        List<AnalysisStatusResponse.EquipmentStatus>
            equipments = new ArrayList<>();

        for (AnalysisResult result : results) {

            if ("COMPLETED".equals(result.getStatus())) {
                completedCount++;
            }

            if ("FAILED".equals(result.getStatus())) {
                failedCount++;
            }

            UploadedFile file = uploadedFileRepository
                .findBySessionIdAndEquipmentId(
                    sessionId,
                    result.getEquipmentId()
                )
                .orElse(null);

            boolean canRetry =
                session.getStatus()
                    == AnalysisSession.Status.FAILED
                    && analysisService.canRetry(result, file);

            equipments.add(
                new AnalysisStatusResponse.EquipmentStatus(
                    result.getEquipmentId(),
                    result.getFileId(),
                    result.getStatus(),
                    result.getErrorCode(),
                    result.getErrorMessage(),
                    canRetry
                )
            );
        }

        int progress = totalCount == 0
            ? 0
            : (completedCount + failedCount)
            * 100 / totalCount;

        return new AnalysisStatusResponse(
            session.getId(),
            session.getStatus().name(),
            totalCount,
            completedCount,
            failedCount,
            progress,
            session.getQueuedAt(),
            session.getStartedAt(),
            session.getAnalyzedAt(),
            session.getFailureCode(),
            session.getFailureReason(),
            equipments
        );
    }

    // 분석 세션 조회
    private AnalysisSession findSession(Long sessionId) {

        return sessionRepository.findById(sessionId)
            .orElseThrow(() ->
                new BusinessException(CommonErrorCode.NOT_FOUND, "분석 세션을 찾을 수 없습니다."
                )
            );
    }

    // 특정 호기의 분석 결과 조회
    private AnalysisResult findResult(
        Long sessionId,
        Long equipmentId
    ) {

        return resultRepository
            .findBySessionIdAndEquipmentId(
                sessionId,
                equipmentId
            )
            .orElseThrow(() ->
                new BusinessException(CommonErrorCode.NOT_FOUND, "호기 분석 결과를 찾을 수 없습니다."
                )
            );
    }

    // 전체 분석 결과 조회
    public AnalysisDetailResponse getDetail(Long sessionId) {

        AnalysisSession session = findSession(sessionId);

        List<AnalysisResult> results =
            resultRepository
                .findAllBySessionIdOrderByEquipmentIdAsc(
                    sessionId
                );

        List<AnalysisDetailResponse.EquipmentResult>
            equipments = new ArrayList<>();

        for (AnalysisResult result : results) {

            Equipment equipment = findEquipment(result.getEquipmentId());

            int totalSensorCount = Math.toIntExact(
                sensorResultRepository.countByResultId(
                    result.getId()
                )
            );

            int reviewedSensorCount = Math.toIntExact(
                sensorResultRepository
                    .countByResultIdAndReviewedTrue(
                        result.getId()
                    )
            );

            boolean reviewed =
                totalSensorCount > 0
                    && totalSensorCount == reviewedSensorCount;

            equipments.add(
                new AnalysisDetailResponse.EquipmentResult(
                    result.getId(),
                    result.getEquipmentId(),
                    equipment.getCode(),
                    equipment.getName(),
                    result.getStatus(),
                    result.getAiStatus(),
                    result.getDataStatus(),
                    result.getHealthIndex(),
                    result.getRiskLevel(),
                    result.getAlarmHours(),
                    result.getJudgedHours(),
                    result.getAiExplanation(),
                    result.getExplanationStatus(),
                    result.getUnanalyzedReason(),
                    totalSensorCount,
                    reviewedSensorCount,
                    reviewed
                )
            );
        }

        return new AnalysisDetailResponse(
            session.getId(),
            session.getDataDate(),
            session.getStatus().name(),
            session.getAiSummary(),
            session.getSummaryStatus().name(),
            session.getStatus()
                == AnalysisSession.Status.SUBMITTED,
            session.getSubmittedBy(),
            session.getSubmittedAt(),
            equipments
        );
    }

    // 설비별 상세 분석 결과 조회
    public EquipmentAnalysisResponse getEquipmentDetail(
        Long sessionId,
        Long equipmentId
    ) {
        AnalysisSession session = findSession(sessionId);

        AnalysisResult result =
            findResult(sessionId, equipmentId);

        Equipment equipment = findEquipment(equipmentId);

        List<SensorResult> sensors =
            sensorResultRepository
                .findAllByResultIdOrderByIdAsc(
                    result.getId()
                );

        List<AnomalyInterval> intervals =
            anomalyIntervalRepository
                .findAllByResultIdOrderByStartTimeAsc(
                    result.getId()
                );

        List<EquipmentAnalysisResponse.SensorDetail>
            sensorDetails = sensors.stream()
            .map(sensor ->
                new EquipmentAnalysisResponse.SensorDetail(
                    sensor.getId(),
                    sensor.getSensorName(),
                    sensor.getAiStatus(),
                    sensor.getAiAlarmMinutes(),
                    sensor.getAiFailureReason(),
                    sensor.isReviewed(),
                    sensor.getReviewedBy(),
                    sensor.getReviewedAt(),
                    sensor.getAiExplanation(),
                    sensor.getExplanationStatus()
                )
            )
            .toList();

        List<EquipmentAnalysisResponse.IntervalDetail>
            intervalDetails = intervals.stream()
            .map(interval ->
                new EquipmentAnalysisResponse.IntervalDetail(
                    interval.getId(),
                    interval.getStartTime(),
                    interval.getEndTime(),
                    interval.getAlarmMinutes(),
                    interval.getMaxScore(),
                    interval.getRiskLevel(),
                    interval.getSensors(),
                    interval.getTopSensors(),
                    interval.getDescription()
                )
            )
            .toList();

        boolean reviewed = !sensors.isEmpty()
            && sensors.stream()
            .allMatch(SensorResult::isReviewed);

        boolean submitted = session.getStatus()
            == AnalysisSession.Status.SUBMITTED;

        return new EquipmentAnalysisResponse(
            session.getId(),
            result.getId(),
            result.getEquipmentId(),

            equipment.getCode(),
            equipment.getName(),
            session.getDataDate(),

            result.getStatus(),
            result.getAiStatus(),
            result.getDataStatus(),
            result.getRiskLevel(),

            result.getHealthIndex(),
            result.getAlarmHours(),
            result.getJudgedHours(),
            result.getFrozenHours(),
            result.getAlarmRatio(),
            result.getPeakScore(),
            result.getAlarmThreshold(),

            result.getWarningMinutes(),
            result.getDangerMinutes(),

            result.getBundleVersion(),
            result.getUnanalyzedReason(),

            result.getAiExplanation(),
            result.getExplanationStatus(),

            submitted,
            reviewed,

            getHealthTrend(session, result),
            sensorDetails,
            intervalDetails
        );
    }

    // 센서 그래프 조회
    // 판정 내역 리포트 내부 조회
    public JudgmentReportResponse findJudgmentReport(
        Long analysisId
    ) {
        AnalysisSession session = findSession(analysisId);

        boolean submitted = session.getStatus()
            == AnalysisSession.Status.SUBMITTED;

        boolean reportAvailable = submitted
            || session.getStatus()
            == AnalysisSession.Status.JUDGING;

        List<JudgmentReportResponse.EquipmentResult>
            equipments = new ArrayList<>();

        if (!reportAvailable) {
            return new JudgmentReportResponse(
                analysisId,
                false,
                submitted,
                equipments
            );
        }

        List<AnalysisResult> results =
            resultRepository
                .findAllBySessionIdOrderByEquipmentIdAsc(
                    analysisId
                );

        for (AnalysisResult result : results) {

            if (!"COMPLETED".equals(result.getStatus())) {
                continue;
            }

            List<SensorResult> sensors =
                sensorResultRepository
                    .findAllByResultIdOrderByIdAsc(
                        result.getId()
                    );

            if (sensors.isEmpty()) {
                continue;
            }

            Equipment equipment =
                findEquipment(result.getEquipmentId());

            List<JudgmentReportResponse.SensorResult>
                sensorResults = sensors.stream()
                .map(sensor ->
                    new JudgmentReportResponse.SensorResult(
                        sensor.getId(),
                        sensor.getSensorName(),
                        sensor.getAiStatus(),
                        sensor.getAiFailureReason(),
                        sensor.isReviewed(),
                        sensor.getAiExplanation(),
                        sensor.getExplanationStatus()
                    )
                )
                .toList();

            equipments.add(
                new JudgmentReportResponse.EquipmentResult(
                    result.getEquipmentId(),
                    equipment.getCode(),
                    sensorResults
                )
            );
        }

        return new JudgmentReportResponse(
            analysisId,
            reportAvailable,
            submitted,
            equipments
        );
    }
    // 점검 및 정비 연동용 센서 결과 내부 조회
    public List<InspectionSensorDetail> findInspectionSensorDetailsByIds(
        List<Long> sensorResultIds
    ) {
        if (sensorResultIds == null || sensorResultIds.isEmpty()) {
            return List.of();
        }

        List<SensorResult> sensors =
            sensorResultRepository.findAllById(sensorResultIds);

        List<Long> resultIds = sensors.stream()
            .map(SensorResult::getResultId)
            .distinct()
            .toList();

        java.util.Map<Long, AnalysisResult> results =
            new java.util.HashMap<>();

        for (AnalysisResult result : resultRepository.findAllById(resultIds)) {
            results.put(result.getId(), result);
        }

        return sensors.stream()
            .map(sensor -> {
                AnalysisResult result = results.get(sensor.getResultId());

                if (result == null) {
                    throw new BusinessException(
                        CommonErrorCode.NOT_FOUND,
                        "호기 분석 결과를 찾을 수 없습니다."
                    );
                }

                return new InspectionSensorDetail(
                    sensor.getId(),
                    result.getSessionId(),
                    result.getEquipmentId(),
                    sensor.getSensorName(),
                    result.getHealthIndex(),
                    result.getRiskLevel(),
                    result.getDataStatus()
                );
            })
            .toList();
    }
    public SensorSeriesResponse getSensorSeries(
        Long sessionId,
        Long equipmentId,
        String sensorName
    ) {
        AnalysisSession session = findSession(sessionId);

        AnalysisResult result =
            findResult(sessionId, equipmentId);

        if (!"COMPLETED".equals(result.getStatus())) {
            throw new BusinessException(CommonErrorCode.CONFLICT,
                "완료된 분석 결과만 조회할 수 있습니다."
            );
        }

        sensorResultRepository
            .findByResultIdAndSensorName(
                result.getId(),
                sensorName
            )
            .orElseThrow(() ->
                new BusinessException(CommonErrorCode.NOT_FOUND, "존재하지 않는 센서입니다."
                )
            );

        UploadedFile file = uploadedFileRepository
            .findByIdAndSessionId(
                result.getFileId(),
                sessionId
            )
            .orElseThrow(() ->
                new BusinessException(CommonErrorCode.NOT_FOUND, "원본 CSV 파일을 찾을 수 없습니다."
                )
            );

        // 원본 센서 데이터 조회
        SensorSeriesResponse.Series sensorSeries =
            readSensorSeries(
                file.getFilePath(),
                sensorName
            );

        // AI 이상 점수 조회
        List<AnomalyScore> scores =
            anomalyScoreRepository
                .findAllByResultIdOrderByScoredAtAsc(
                    result.getId()
                );

        List<String> scoreTimestamps = scores.stream()
            .map(score -> formatUtc(score.getScoredAt()))
            .toList();

        List<Double> scoreValues = scores.stream()
            .map(AnomalyScore::getAnomalyScore)
            .toList();

        SensorSeriesResponse.Series anomalySeries =
            scores.isEmpty()
                ? null
                : new SensorSeriesResponse.Series(
                60,
                scoreTimestamps,
                scoreValues
            );

        // 이상 발생 구간 조회
        List<SensorSeriesResponse.Interval> intervals =
            anomalyIntervalRepository
                .findAllByResultIdOrderByStartTimeAsc(
                    result.getId()
                )
                .stream()
                .map(interval ->
                    new SensorSeriesResponse.Interval(
                        formatUtc(interval.getStartTime()),
                        formatUtc(interval.getEndTime()),
                        interval.getRiskLevel()
                    )
                )
                .toList();

        return new SensorSeriesResponse(
            session.getId(),
            equipmentId,
            sensorName,
            formatUtc(file.getStartTimestamp()),
            formatUtc(file.getEndTimestamp()),
            result.getAlarmThreshold(),
            sensorSeries,
            anomalySeries,
            intervals
        );
    }

    // 원본 CSV에서 특정 센서 데이터 읽기
    private SensorSeriesResponse.Series readSensorSeries(
        String filePath,
        String sensorName
    ) {
        List<String> timestamps = new ArrayList<>();
        List<Double> values = new ArrayList<>();

        try {
            byte[] csv = csvStorageService.read(filePath);

            try (
                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        new ByteArrayInputStream(csv),
                        StandardCharsets.UTF_8
                    )
                )
            ) {
                String header = reader.readLine();

                if (header == null) {
                    throw new BusinessException(CommonErrorCode.CSV_INVALID, "CSV 파일이 비어 있습니다."
                    );
                }

                header = header.replace("\uFEFF", "");

                String[] columns = header.split(",", -1);

                int timestampIndex = -1;
                int sensorIndex = -1;

                for (int i = 0; i < columns.length; i++) {

                    String column = columns[i]
                        .trim()
                        .replace("\"", "");

                    if ("timestamp".equals(column)) {
                        timestampIndex = i;
                    }

                    if (sensorName.equals(column)) {
                        sensorIndex = i;
                    }
                }

                if (timestampIndex < 0 || sensorIndex < 0) {
                    throw new BusinessException(CommonErrorCode.CSV_INVALID, "CSV에 필요한 센서 열이 없습니다."
                    );
                }

                String line;

                while ((line = reader.readLine()) != null) {

                    if (line.isBlank()) {
                        continue;
                    }

                    String[] row = line.split(",", -1);

                    if (row.length <= Math.max(
                        timestampIndex,
                        sensorIndex
                    )) {
                        throw new BusinessException(CommonErrorCode.CSV_INVALID, "CSV 데이터 형식이 잘못되었습니다."
                        );
                    }

                    String timestamp = row[timestampIndex]
                        .trim()
                        .replace("\"", "");

                    String value = row[sensorIndex]
                        .trim()
                        .replace("\"", "");

                    timestamps.add(
                        normalizeTimestamp(timestamp)
                    );

                    values.add(
                        value.isBlank()
                            ? null
                            : Double.parseDouble(value)
                    );
                }
            }

        } catch (IOException e) {

            throw new BusinessException(CommonErrorCode.INTERNAL_ERROR,
                "원본 CSV를 읽을 수 없습니다."
            );
        }

        return new SensorSeriesResponse.Series(
            10,
            timestamps,
            values
        );
    }

    // CSV 시각을 UTC 형식으로 변환
    private String normalizeTimestamp(String timestamp) {

        String normalized = timestamp.replace(" ", "T");

        try {
            return OffsetDateTime.parse(normalized)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .format(
                    java.time.format.DateTimeFormatter
                        .ISO_OFFSET_DATE_TIME
                );

        } catch (java.time.format.DateTimeParseException e) {

            return formatUtc(
                LocalDateTime.parse(normalized)
            );
        }
    }

    // DB 시각을 UTC 문자열로 변환
    private String formatUtc(LocalDateTime dateTime) {

        if (dateTime == null) {
            return null;
        }

        return dateTime
            .atOffset(ZoneOffset.UTC)
            .format(
                java.time.format.DateTimeFormatter
                    .ISO_OFFSET_DATE_TIME
            );
    }

    // 호기별 최근 7일 건강지수 추이 조회
    private List<EquipmentAnalysisResponse.HealthTrend> getHealthTrend(
        AnalysisSession session,
        AnalysisResult currentResult
    ) {
        LocalDate endDate = session.getDataDate();
        LocalDate startDate = endDate.minusDays(6);

        List<AnalysisResult> results = resultRepository.findHealthTrend(
            currentResult.getEquipmentId(),
            startDate,
            endDate,
            AnalysisSession.Status.SUBMITTED
        );

        List<EquipmentAnalysisResponse.HealthTrend> trends = new ArrayList<>();

        for (AnalysisResult result : results) {
            AnalysisSession pastSession = findSession(result.getSessionId());
            trends.add(new EquipmentAnalysisResponse.HealthTrend(
                pastSession.getDataDate(),
                result.getHealthIndex(),
                result.getRiskLevel()
            ));
        }

        boolean alreadyIncluded = trends.stream()
            .anyMatch(trend -> endDate.equals(trend.dataDate()));

        if (!alreadyIncluded
            && "COMPLETED".equals(currentResult.getStatus())) {
            trends.add(new EquipmentAnalysisResponse.HealthTrend(
                endDate,
                currentResult.getHealthIndex(),
                currentResult.getRiskLevel()
            ));
        }

        trends.sort(Comparator.comparing(
            EquipmentAnalysisResponse.HealthTrend::dataDate
        ));

        return trends;
    }
    // 설비 기본 정보 조회
    private Equipment findEquipment(Long equipmentId) {
        return equipmentRepository.findById(equipmentId)
            .orElseThrow(() -> new BusinessException(CommonErrorCode.NOT_FOUND, "설비를 찾을 수 없습니다."
            ));
    }

}
