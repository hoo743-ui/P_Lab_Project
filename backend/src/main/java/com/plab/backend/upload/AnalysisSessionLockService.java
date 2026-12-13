
package com.plab.backend.upload;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AnalysisSessionLockService {

    private final AnalysisSessionRepository sessions;

    @Transactional(propagation = Propagation.MANDATORY)
    public Optional<AnalysisSession> lock(long sessionId) {
        return sessions.findByIdForUpdate(sessionId);
    }
}
