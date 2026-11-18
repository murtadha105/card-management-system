package bh.beyonmoney.cardsystem.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import bh.beyonmoney.cardsystem.service.AccessRequestService;
import bh.beyonmoney.cardsystem.service.PasswordResetService;
import bh.beyonmoney.cardsystem.service.RequestCooldown;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;

/** "Forgot password" and "Account locked" forms: the same email cannot send a second request within 2 minutes */
class RequestCooldownTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    /** A clock the test can move forward. */
    static class TestClock extends Clock {
        Instant now = Instant.parse("2026-11-18T10:00:00Z");
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    @Test
    void everythingHolds() {
        TestClock clock = new TestClock();
        RequestCooldown cooldown = new RequestCooldown(clock, Duration.ofMinutes(2));

        check("the first request is allowed", cooldown.tryAcquire("reset", "a@x.com"));
        check("the same email again at once is refused", !cooldown.tryAcquire("reset", "a@x.com"));
        check("the email is compared without case or spaces", !cooldown.tryAcquire("reset", "  A@X.com "));
        check("another email is allowed", cooldown.tryAcquire("reset", "b@x.com"));
        check("the same email on another form is allowed", cooldown.tryAcquire("unlock", "a@x.com"));
        clock.now = clock.now.plusSeconds(119);
        check("after 119 seconds it is still refused", !cooldown.tryAcquire("reset", "a@x.com"));
        clock.now = clock.now.plusSeconds(2);
        check("after 2 minutes it is allowed again", cooldown.tryAcquire("reset", "a@x.com"));
        check("a refused request does not restart the wait", !cooldown.tryAcquire("reset", "a@x.com"));

        // the controller: a refused request sends nothing and shows a red message
        PasswordResetService reset = mock(PasswordResetService.class);
        AccessRequestService access = mock(AccessRequestService.class);
        PageController ctl = new PageController(null, null, null, null, null, "http://x", access, null, reset, new RequestCooldown(clock, Duration.ofMinutes(2)));
        RedirectAttributesModelMap r1 = new RedirectAttributesModelMap();
        String v1 = ctl.forgotSubmit("c@x.com", r1);
        RedirectAttributesModelMap r2 = new RedirectAttributesModelMap();
        String v2 = ctl.forgotSubmit("c@x.com", r2);
        check("first forgot-password: success message and back to sign-in", v1.equals("redirect:/login") && r1.getFlashAttributes().containsKey("success"));
        check("second forgot-password within 2 minutes: red message, back to the form", v2.equals("redirect:/forgot-password") && String.valueOf(r2.getFlashAttributes().get("error")).contains("wait 2 minutes"));
        verify(reset, times(1)).request("c@x.com");
        check("the second request mailed nothing", true);

        RedirectAttributesModelMap r3 = new RedirectAttributesModelMap();
        ctl.lockedSubmit("d@x.com", null, new RedirectAttributesModelMap());
        String v3 = ctl.lockedSubmit("d@x.com", null, r3);
        check("second unlock request within 2 minutes: red message, nothing sent", v3.equals("redirect:/account-locked") && r3.getFlashAttributes().containsKey("error"));
        verify(access, times(1)).submit(any(), any(), any());
        verify(access, never()).submit(org.mockito.ArgumentMatchers.eq("zzz"), any(), any());
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
