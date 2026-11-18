package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import bh.beyonmoney.cardsystem.repository.EmailTokenRepository;
import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.AccountStatus;
import bh.beyonmoney.cardsystem.staff.EmailToken;
import bh.beyonmoney.cardsystem.staff.StaffAccount;
import bh.beyonmoney.cardsystem.staff.TokenType;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

/** The invite link and the reset link work once, and only until they expire */
class LinkTokenTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }
    static String refusedWith(Runnable r) { try { r.run(); return null; } catch (IllegalArgumentException e) { return e.getMessage(); } }

    /** The database, as far as the links are concerned: one table, updated the way the real query updates it. */
    static class Fixture {
        final Map<String, EmailToken> byHash = new HashMap<>();
        final EmailTokenRepository repo = mock(EmailTokenRepository.class);
        final StaffAccountRepository staffRepo = mock(StaffAccountRepository.class);
        final StaffAccount staff = mock(StaffAccount.class);
        final PasswordEncoder encoder = mock(PasswordEncoder.class);
        final AuditService audit = mock(AuditService.class);
        final TokenService tokens;
        final StaffManagementService service;
        boolean anotherRequestWonTheRace = false;

        Fixture() {
            SettingsService settings = mock(SettingsService.class);
            when(settings.intValue(anyString(), anyInt())).thenAnswer(i -> i.getArgument(1));
            tokens = new TokenService(repo, settings);
            when(repo.findByTokenHash(anyString())).thenAnswer(i -> Optional.ofNullable(byHash.get(i.<String>getArgument(0))));
            when(repo.save(any(EmailToken.class))).thenAnswer(i -> {
                EmailToken t = i.getArgument(0);
                ReflectionTestUtils.setField(t, "id", (long) (byHash.size() + 1));
                byHash.put(t.getTokenHash(), t);
                return t;
            });
            // the real query: only a link that is still unused and not expired changes, and only once
            when(repo.claim(any(), any())).thenAnswer(i -> {
                if (anotherRequestWonTheRace) { return 0; }
                for (EmailToken t : byHash.values()) {
                    if (t.getId().equals(i.getArgument(0)) && t.getUsedAt() == null
                            && t.getExpiresAt().isAfter(i.<LocalDateTime>getArgument(1))) {
                        t.setUsedAt(i.getArgument(1));
                        return 1;
                    }
                }
                return 0;
            });
            when(staff.getId()).thenReturn(uid(1));
            when(staff.getStatus()).thenReturn(AccountStatus.ACTIVE);
            when(staffRepo.findById(uid(1))).thenReturn(Optional.of(staff));
            when(encoder.encode(anyString())).thenReturn("HASH");
            service = new StaffManagementService(staffRepo, encoder, tokens, audit);
        }

        EmailToken tokenOf(String raw) { return byHash.get(TokenService.hash(raw)); }
    }

    static final String STRONG = "Abcdef1!";

    @Test
    void everythingHolds() {
        for (TokenType type : TokenType.values()) {
            String kind = type.name();

            // a link works once
            Fixture f = new Fixture();
            String raw = f.tokens.createToken(uid(1), type, uid(9));
            check(kind + ": the first use sets the password", refusedWith(() -> f.service.setPassword(raw, STRONG, STRONG)) == null);
            verify(f.staff, times(1)).setPasswordHash("HASH");
            check(kind + ": the link is marked as used", f.tokenOf(raw).getUsedAt() != null);
            String again = refusedWith(() -> f.service.setPassword(raw, "Zzzzzz9?", "Zzzzzz9?"));
            check(kind + ": the same link a second time is refused", again != null && again.contains("already used"));
            verify(f.staff, times(1)).setPasswordHash(anyString());

            // a new link first closes the older ones
            Fixture g = new Fixture();
            g.tokens.createToken(uid(1), type, uid(9));
            verify(g.repo, times(1)).closeOpenLinks(eq(uid(1)), eq(type), any());

            // an expired link
            Fixture h = new Fixture();
            String old = h.tokens.createToken(uid(1), type, uid(9));
            ReflectionTestUtils.setField(h.tokenOf(old), "expiresAt", LocalDateTime.now().minusMinutes(1));
            String expired = refusedWith(() -> h.service.setPassword(old, STRONG, STRONG));
            check(kind + ": an expired link is refused", expired != null && expired.contains("expired"));
            verify(h.staff, never()).setPasswordHash(anyString());

            // a link that does not exist
            Fixture j = new Fixture();
            check(kind + ": an unknown link is refused", refusedWith(() -> j.service.setPassword("not-a-link", STRONG, STRONG)) != null);

            // a weak password does not use up the link
            Fixture k = new Fixture();
            String keep = k.tokens.createToken(uid(1), type, uid(9));
            check(kind + ": a weak password is refused", refusedWith(() -> k.service.setPassword(keep, "weak", "weak")) != null);
            check(kind + ": and the link is still unused", k.tokenOf(keep).getUsedAt() == null);
            check(kind + ": a strong password then works with the same link", refusedWith(() -> k.service.setPassword(keep, STRONG, STRONG)) == null);

            // two requests at the same moment: the one that loses the race changes nothing
            Fixture m = new Fixture();
            String raced = m.tokens.createToken(uid(1), type, uid(9));
            m.anotherRequestWonTheRace = true;
            String lost = refusedWith(() -> m.service.setPassword(raced, STRONG, STRONG));
            check(kind + ": the request that loses the race is refused", lost != null && lost.contains("already used"));
            verify(m.staff, never()).setPasswordHash(anyString());

            // after a password is set, no other link of the account stays open
            Fixture n = new Fixture();
            String used = n.tokens.createToken(uid(1), type, uid(9));
            n.service.setPassword(used, STRONG, STRONG);
            verify(n.repo, times(1)).closeAllOpenLinks(eq(uid(1)), any());

            // a disabled account cannot use a link
            Fixture p = new Fixture();
            when(p.staff.getStatus()).thenReturn(AccountStatus.DISABLED);
            String dis = p.tokens.createToken(uid(1), type, uid(9));
            check(kind + ": a disabled account is refused and the link stays unused",
                    refusedWith(() -> p.service.setPassword(dis, STRONG, STRONG)) != null && p.tokenOf(dis).getUsedAt() == null);
        }
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
