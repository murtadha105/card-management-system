package bh.beyonmoney.cardsystem.config;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.Role;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** A staff member who is disabled or locked while signed in is signed out on the next request. */
class ActiveAccountFilterTest {

    private final StaffAccountRepository repository = mock(StaffAccountRepository.class);
    private final ActiveAccountFilter filter = new ActiveAccountFilter(repository);

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private void signedIn(String email, AccountStatus statusNow) {
        StaffAccount staff = new StaffAccount("Agent One", email, "hash", Role.SUPPORT_AGENT);
        staff.setStatus(statusNow);
        when(repository.findByEmail(email)).thenReturn(Optional.of(staff));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                email, "n/a", AuthorityUtils.createAuthorityList("ROLE_SUPPORT_AGENT")));
    }

    private MockHttpServletRequest requestWithSession(String path, MockHttpSession session) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        request.setSession(session);
        return request;
    }

    @Test
    void anActiveStaffMemberContinuesNormally() throws Exception {
        signedIn("agent@example.com", AccountStatus.ACTIVE);
        MockHttpSession session = new MockHttpSession();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/agent/chats", session), response, chain);

        assertNotNull(chain.getRequest(), "the request must reach the page");
        assertNull(response.getRedirectedUrl());
        assertFalse(session.isInvalid());
    }

    @Test
    void aSessionOpenedWithTheOldPasswordEndsWhenThePasswordChanges() throws Exception {
        signedIn("agent@example.com", AccountStatus.ACTIVE);
        MockHttpSession session = new MockHttpSession();
        filter.doFilter(requestWithSession("/agent/chats", session), new MockHttpServletResponse(), new MockFilterChain());

        StaffAccount changed = new StaffAccount("Agent One", "agent@example.com", "new-hash", Role.SUPPORT_AGENT);
        when(repository.findByEmail("agent@example.com")).thenReturn(Optional.of(changed));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/agent/chats", session), response, chain);

        assertNull(chain.getRequest(), "the old session must not reach the page");
        assertEquals("/login?expired", response.getRedirectedUrl());
        assertTrue(session.isInvalid());
    }

    @Test
    void anotherPersonSigningInOnTheSameSessionIsNotSignedOut() throws Exception {
        signedIn("agent@example.com", AccountStatus.ACTIVE);
        MockHttpSession session = new MockHttpSession();
        filter.doFilter(requestWithSession("/agent/chats", session), new MockHttpServletResponse(), new MockFilterChain());

        StaffAccount other = new StaffAccount("Cards One", "cards@example.com", "other-hash", Role.CARDS_TEAM);
        when(repository.findByEmail("cards@example.com")).thenReturn(Optional.of(other));
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "cards@example.com", "n/a", AuthorityUtils.createAuthorityList("ROLE_CARDS_TEAM")));
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/cards", session), response, chain);

        assertNotNull(chain.getRequest(), "a different person on the same session must reach the page");
        assertNull(response.getRedirectedUrl());
    }

    @Test
    void theSameSessionKeepsWorkingWhileThePasswordIsTheSame() throws Exception {
        signedIn("agent@example.com", AccountStatus.ACTIVE);
        MockHttpSession session = new MockHttpSession();
        filter.doFilter(requestWithSession("/agent/chats", session), new MockHttpServletResponse(), new MockFilterChain());
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/agent/requests", session), response, chain);

        assertNotNull(chain.getRequest());
        assertNull(response.getRedirectedUrl());
    }

    @Test
    void aDisabledStaffMemberIsSignedOutAndSentToSignIn() throws Exception {
        signedIn("agent@example.com", AccountStatus.DISABLED);
        MockHttpSession session = new MockHttpSession();
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/agent/chats", session), response, chain);

        assertNull(chain.getRequest(), "the page must not be reached");
        assertEquals("/login?disabled", response.getRedirectedUrl());
        assertTrue(session.isInvalid(), "the session must end");
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void aLockedStaffMemberIsSentToTheLockedPage() throws Exception {
        signedIn("agent@example.com", AccountStatus.LOCKED);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/cards", new MockHttpSession()), response, chain);

        assertNull(chain.getRequest());
        assertEquals("/account-locked", response.getRedirectedUrl());
    }

    @Test
    void aDeletedAccountIsSignedOut() throws Exception {
        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                "gone@example.com", "n/a", AuthorityUtils.createAuthorityList("ROLE_SUPPORT_AGENT")));
        when(repository.findByEmail("gone@example.com")).thenReturn(Optional.empty());
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/agent", new MockHttpSession()), response, chain);

        assertNull(chain.getRequest());
        assertEquals("/login?disabled", response.getRedirectedUrl());
    }

    @Test
    void aVisitorWhoIsNotSignedInIsNotTouched() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/chat", new MockHttpSession()), response, chain);

        assertNotNull(chain.getRequest());
        assertNull(response.getRedirectedUrl());
    }

    @Test
    void stylesAndScriptsSkipTheDatabaseLookup() throws Exception {
        signedIn("agent@example.com", AccountStatus.DISABLED);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(requestWithSession("/css/app.css", new MockHttpSession()), response, chain);

        assertNotNull(chain.getRequest(), "static files are served without the check");
        assertNull(response.getRedirectedUrl());
    }
}
