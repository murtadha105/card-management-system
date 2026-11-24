package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.AccessRequestRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccessRequest;
import bh.beyonmoney.cardsystem.staff.AccessRequestStatus;
import bh.beyonmoney.cardsystem.staff.AccessRequestType;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Maker-checker for access requests: a System Admin cannot decide a request that was made in their own name, and
 * another System Admin can. The check comes before any mail is sent or any account is changed.
 */
class AccessRequestOwnRequestTest {

    private static final String OWNER = "mariam@x";
    private static final String OTHER = "second.admin@x";

    private AccessRequestRepository requests;
    private MailService mail;
    private LoginAttemptService logins;
    private StaffManagementService management;
    private AuditService audit;
    private AccessRequest request;
    private StaffAccount owner;
    private AccessRequestService service;

    private void build() {
        requests = mock(AccessRequestRepository.class);
        StaffAccountRepository staff = mock(StaffAccountRepository.class);
        mail = mock(MailService.class);
        logins = mock(LoginAttemptService.class);
        management = mock(StaffManagementService.class);
        audit = mock(AuditService.class);

        owner = account(1, OWNER);
        StaffAccount other = account(2, OTHER);
        when(staff.findByEmail(OWNER)).thenReturn(Optional.of(owner));
        when(staff.findByEmail(OTHER)).thenReturn(Optional.of(other));
        when(staff.findById(uid(1))).thenReturn(Optional.of(owner));

        // The request was made by the owner: "my account is locked".
        request = new AccessRequest(uid(1), AccessRequestType.ACCOUNT_LOCKED, "locked");
        when(requests.findById(uid(50))).thenReturn(Optional.of(request));

        service = new AccessRequestService(requests, staff, mock(TokenService.class), mail,
                "http://localhost:8082", logins, management, audit);
    }

    private StaffAccount account(int n, String email) {
        StaffAccount a = mock(StaffAccount.class);
        when(a.getId()).thenReturn(uid(n));
        when(a.getEmail()).thenReturn(email);
        when(a.getFullName()).thenReturn("Admin " + n);
        when(a.getStatus()).thenReturn(AccountStatus.ACTIVE);
        return a;
    }

    @Test
    @DisplayName("Approving your own request is refused with a clear message")
    void approvingYourOwnRequestIsRefused() {
        build();

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.approve(uid(50), OWNER, "ok", false));

        assertEquals("You cannot decide your own request. Another System Admin must decide it.", e.getMessage());
    }

    @Test
    @DisplayName("Rejecting your own request is refused")
    void rejectingYourOwnRequestIsRefused() {
        build();

        assertThrows(IllegalArgumentException.class, () -> service.reject(uid(50), OWNER, "no"));
        assertEquals(AccessRequestStatus.PENDING, request.getStatus());
    }

    @Test
    @DisplayName("Enabling and approving your own request is refused")
    void enablingYourOwnRequestIsRefused() {
        build();
        // A disabled account is the case where enableAndApprove would otherwise go ahead, so only the own-request check can stop it.
        when(owner.getStatus()).thenReturn(AccountStatus.DISABLED);

        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> service.enableAndApprove(uid(50), OWNER, "ok"));

        assertEquals("You cannot decide your own request. Another System Admin must decide it.", e.getMessage());
        verify(management, never()).enable(any(UUID.class));
    }

    @Test
    @DisplayName("A refused decision changes nothing: no unlock, no mail, no save, no audit row")
    void aRefusedDecisionChangesNothing() {
        build();

        assertThrows(IllegalArgumentException.class, () -> service.approve(uid(50), OWNER, "ok", false));

        verify(logins, never()).unlock(any(UUID.class));
        verify(mail, never()).send(anyString(), anyString(), anyString());
        verify(requests, never()).save(any(AccessRequest.class));
        verify(audit, never()).logCurrentUser(any(AuditAction.class), anyString());
        assertEquals(AccessRequestStatus.PENDING, request.getStatus());
    }

    @Test
    @DisplayName("Another System Admin can approve it: the account is unlocked and the request is decided by that admin")
    void anotherAdminCanApprove() {
        build();

        service.approve(uid(50), OTHER, "ok", false);

        verify(logins).unlock(uid(1));
        verify(mail).send(eq(OWNER), anyString(), anyString());
        verify(requests).save(request);
        assertEquals(AccessRequestStatus.APPROVED, request.getStatus());
        assertEquals(uid(2), request.getDecidedBy());
    }

    @Test
    @DisplayName("Another System Admin can reject it with a reason")
    void anotherAdminCanReject() {
        build();

        service.reject(uid(50), OTHER, "not needed");

        assertEquals(AccessRequestStatus.REJECTED, request.getStatus());
        assertTrue(request.getDecidedBy().equals(uid(2)));
        verify(requests).save(request);
    }
}
