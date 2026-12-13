package com.plab.backend.dashboard;

import com.plab.backend.global.exception.BusinessException;
import com.plab.backend.global.exception.CommonErrorCode;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class DashboardControllerTest {
    private final DashboardService service = mock(DashboardService.class);
    private final DashboardController controller = new DashboardController(service);
    private final LocalDate date = LocalDate.of(2026, 12, 8);

    private UsernamePasswordAuthenticationToken auth(String role) {
        return UsernamePasswordAuthenticationToken.authenticated("test@example.com", null,
                AuthorityUtils.createAuthorityList("ROLE_" + role));
    }

    @Test void unauthenticatedRequestsAreRejected() {
        assertEquals(CommonErrorCode.UNAUTHORIZED,
                assertThrows(BusinessException.class, () -> controller.field(null, date)).getErrorCode());
        var anonymous = new AnonymousAuthenticationToken("key", "anonymousUser",
                AuthorityUtils.createAuthorityList("ROLE_ANONYMOUS"));
        assertEquals(CommonErrorCode.UNAUTHORIZED,
                assertThrows(BusinessException.class, () -> controller.admin(anonymous, date)).getErrorCode());
        verifyNoInteractions(service);
    }

    @Test void wrongRoleCannotReadDashboardOrStatistics() {
        assertEquals(CommonErrorCode.FORBIDDEN,
                assertThrows(BusinessException.class, () -> controller.field(auth("ADMIN"), date)).getErrorCode());
        assertEquals(CommonErrorCode.FORBIDDEN,
                assertThrows(BusinessException.class, () -> controller.admin(auth("USER"), date)).getErrorCode());
        assertEquals(CommonErrorCode.FORBIDDEN,
                assertThrows(BusinessException.class, () -> controller.statistics(auth("USER"), date, 20L)).getErrorCode());
        verifyNoInteractions(service);
    }

    @Test void validRolesReachService() {
        controller.field(auth("USER"), date);
        controller.admin(auth("ADMIN"), date);
        controller.statistics(auth("ADMIN"), date, 20L);
        verify(service).field(date);
        verify(service).admin(date);
        verify(service).statistics(date, 20L);
    }
}
