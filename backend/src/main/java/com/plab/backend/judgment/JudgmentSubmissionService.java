package com.plab.backend.judgment;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import com.plab.backend.judgment.dto.JudgmentListResponse.SubmissionStatus;
import com.plab.backend.judgment.dto.JudgmentSubmissionResponse;
import com.plab.backend.judgment.dto.JudgmentSubmissionResponse.SubmittedBy;
import com.plab.backend.user.User;
import com.plab.backend.user.UserService;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class JudgmentSubmissionService {

    private final Optional<JudgmentAnalysisGateway> analysisGateway;
    private final JudgmentSubmissionReadiness readiness;
    private final UserService users;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public JudgmentSubmissionResponse submit(long analysisId, String actorEmail) {
        var gateway = analysisGateway.orElseThrow(
                () -> new BusinessException(JudgmentErrorCode.ANALYSIS_UNAVAILABLE));
        var actor = users.me(actorEmail).user();
        if (actor.role() != User.Role.USER) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }

        var state = gateway.findSubmissionForUpdate(analysisId)
                .orElseThrow(() -> new BusinessException(JudgmentErrorCode.ANALYSIS_NOT_FOUND));
        var submitted = state.submitted().orElseGet(() -> {
            if (!state.reportOpen()) {
                throw new BusinessException(JudgmentErrorCode.ANALYSIS_NOT_COMPLETED);
            }
            readiness.blockingError(gateway.getReviewProgress(analysisId)).ifPresent(error -> {
                throw new BusinessException(error);
            });
            var now = LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.SECONDS);
            return gateway.submit(analysisId, actor.id(), now);
        });
        String name = submitted.submittedBy() == actor.id() ? actor.name()
                : Objects.requireNonNull(users.findProfilesByIds(List.of(submitted.submittedBy()))
                        .get(submitted.submittedBy()), "Missing analysis submitter").name();
        return new JudgmentSubmissionResponse(analysisId, SubmissionStatus.SUBMITTED,
                new SubmittedBy(submitted.submittedBy(), name), submitted.submittedAt().toInstant(ZoneOffset.UTC));
    }
}
