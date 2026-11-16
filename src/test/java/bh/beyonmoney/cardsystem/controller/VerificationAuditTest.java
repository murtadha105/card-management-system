package bh.beyonmoney.cardsystem.controller;

import bh.beyonmoney.cardsystem.service.AuditService;
import bh.beyonmoney.cardsystem.service.ChatService;
import bh.beyonmoney.cardsystem.service.ChatWorkspace;
import bh.beyonmoney.cardsystem.service.VerificationService;
import bh.beyonmoney.cardsystem.service.VerifiedCustomers;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import jakarta.servlet.http.HttpSession;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

import java.util.Optional;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The audit line of a verification states the result of the registered mobile number, because it is the
 * required check: without it a reviewer cannot tell why a check failed.
 */
class VerificationAuditTest {

    private AuditService audit;
    private VerificationController controller;
    private Authentication agent;

    @BeforeEach
    void build() {
        audit = mock(AuditService.class);
        ChatService chats = mock(ChatService.class);
        controller = new VerificationController(chats, new VerificationService(), mock(VerifiedCustomers.class), audit);

        agent = mock(Authentication.class);
        when(agent.getName()).thenReturn("agent@x");
        ChatWorkspace chat = mock(ChatWorkspace.class);
        when(chat.customerRef()).thenReturn("340516482983");
        when(chat.status()).thenReturn("ACTIVE");
        when(chats.workspace("CHT-1", "agent@x")).thenReturn(Optional.of(chat));
    }

    @Test
    @DisplayName("A check that fails on the mobile number says so in the audit log")
    void failedOnMobileIsNamed() {
        controller.submitForChat("CHT-1", "MATCH", "MATCH", "MATCH", "NONE", "NO_MATCH",
                mock(HttpSession.class), agent, new RedirectAttributesModelMap());

        verify(audit).logCurrentUser(eq(AuditAction.VERIFICATION_FAILED), contains("mobile wrong"));
    }

    @Test
    @DisplayName("A passed check records that the mobile number matched")
    void passedRecordsMobile() {
        controller.submitForChat("CHT-1", "MATCH", "NONE", "MATCH", "NONE", "MATCH",
                mock(HttpSession.class), agent, new RedirectAttributesModelMap());

        verify(audit).logCurrentUser(eq(AuditAction.VERIFICATION_PASSED), contains("mobile ok"));
    }
}
