package com.plab.backend.judgment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class JudgmentRepositoryTest {

    private static final long SENSOR_RESULT_ID = 801L;
    private static final long FIELD_USER_ID = 101L;
    private static final long ADMIN_ID = 102L;
    private static final LocalDateTime JUDGED_AT = LocalDateTime.of(2026, 12, 8, 9, 0);

    @Autowired
    private JudgmentRepository judgmentRepository;

    @Autowired
    private EntityManager entityManager;

    @Autowired
    private JudgmentService judgmentService;

    @Test
    void findsSummariesByJudgmentIdAndOmitsMissingIds() {
        var first = judgmentRepository.saveAndFlush(
                Judgment.create(SENSOR_RESULT_ID, FIELD_USER_ID, Judgment.Decision.NORMAL, JUDGED_AT));
        var second = judgmentRepository.saveAndFlush(
                Judgment.create(SENSOR_RESULT_ID + 1, FIELD_USER_ID, Judgment.Decision.NORMAL, JUDGED_AT));
        second.update(ADMIN_ID, Judgment.Decision.ACTUAL_ANOMALY, JUDGED_AT.plusMinutes(1));
        judgmentRepository.flush();
        entityManager.clear();

        assertThat(judgmentService.findSummariesByIds(List.of(first.getId(), Long.MAX_VALUE, second.getId())))
                .hasSize(2)
                .containsEntry(first.getId(),
                        new JudgmentService.JudgmentSummary(SENSOR_RESULT_ID, Judgment.Decision.NORMAL))
                .containsEntry(second.getId(),
                        new JudgmentService.JudgmentSummary(SENSOR_RESULT_ID + 1, Judgment.Decision.ACTUAL_ANOMALY));
        assertThat(judgmentService.findSummariesByIds(List.of())).isEmpty();
    }

    @Test
    void findsBySensorResultAndKeepsIdAfterUpdate() {
        var saved = judgmentRepository.saveAndFlush(
                Judgment.create(SENSOR_RESULT_ID, FIELD_USER_ID, Judgment.Decision.NORMAL, JUDGED_AT));
        Long originalId = saved.getId();
        assertThat(originalId).isNotNull();
        entityManager.clear();

        var judgment = judgmentRepository.findBySensorResultId(SENSOR_RESULT_ID).orElseThrow();
        assertThat(judgment.getId()).isEqualTo(originalId);
        assertThat(judgment.getJudgment()).isEqualTo(Judgment.Decision.NORMAL);

        LocalDateTime modifiedAt = JUDGED_AT.plusMinutes(1);
        judgment.update(ADMIN_ID, Judgment.Decision.ACTUAL_ANOMALY, modifiedAt);
        judgmentRepository.flush();
        entityManager.clear();

        var modified = judgmentRepository.findBySensorResultId(SENSOR_RESULT_ID).orElseThrow();
        assertThat(modified.getId()).isEqualTo(originalId);
        assertThat(modified.getJudgedById()).isEqualTo(ADMIN_ID);
        assertThat(modified.getJudgment()).isEqualTo(Judgment.Decision.ACTUAL_ANOMALY);
        assertThat(modified.getJudgedAt()).isEqualTo(modifiedAt);
    }

    @Test
    void databaseRejectsSecondJudgmentForTheSameSensorResult() {
        judgmentRepository.saveAndFlush(
                Judgment.create(SENSOR_RESULT_ID, FIELD_USER_ID, Judgment.Decision.NORMAL, JUDGED_AT));

        var duplicate = Judgment.create(SENSOR_RESULT_ID, ADMIN_ID, Judgment.Decision.ACTUAL_ANOMALY, JUDGED_AT);
        assertThatThrownBy(() -> judgmentRepository.saveAndFlush(duplicate))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
