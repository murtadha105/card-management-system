package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import java.util.*;
import org.junit.jupiter.api.Test;

/** Follow-up of a customer who said not solved and agreed to be contacted */
class RatingFollowUpServiceTest {
    private static final List<org.junit.jupiter.api.function.Executable> RESULTS = new ArrayList<>();
    static void check(String n, boolean ok) { RESULTS.add(() -> org.junit.jupiter.api.Assertions.assertTrue(ok, n)); }

    @Test
    void everythingHolds() {
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        ChatRatingRepository ratings = mock(ChatRatingRepository.class);
        AuditService audit = mock(AuditService.class);
        ChatSession chat = mock(ChatSession.class);
        when(chat.getId()).thenReturn(uid(1)); when(chat.getChatNumber()).thenReturn("CH-1"); when(chat.getCustomerId()).thenReturn(uid(9));
        when(chats.findByChatNumber("CH-1")).thenReturn(Optional.of(chat));
        RatingFollowUpService s = new RatingFollowUpService(chats, ratings, audit);

        ChatRating down = new ChatRating(uid(1), false, "slow", true);
        when(ratings.findByChatId(uid(1))).thenReturn(Optional.of(down));
        s.markContacted("CH-1");
        check("a thumbs down with permission is marked contacted", down.getContactedAt() != null);
        verify(audit, times(1)).logCurrentUser(eq(AuditAction.RATING_FOLLOWED_UP), anyString(), any(AuditContext.class));
        s.markContacted("CH-1");
        check("marking twice writes no second audit line", true);
        verify(audit, times(1)).logCurrentUser(eq(AuditAction.RATING_FOLLOWED_UP), anyString(), any(AuditContext.class));

        ChatRating noPermission = new ChatRating(uid(1), false, null, false);
        when(ratings.findByChatId(uid(1))).thenReturn(Optional.of(noPermission));
        boolean refused = false;
        try { s.markContacted("CH-1"); } catch (IllegalArgumentException e) { refused = true; }
        check("a customer who did not agree cannot be marked", refused && noPermission.getContactedAt() == null);

        ChatRating up = new ChatRating(uid(1), true, null, true);
        when(ratings.findByChatId(uid(1))).thenReturn(Optional.of(up));
        refused = false;
        try { s.markContacted("CH-1"); } catch (IllegalArgumentException e) { refused = true; }
        check("a thumbs up cannot be marked", refused);

        refused = false;
        try { s.markContacted("CH-404"); } catch (IllegalArgumentException e) { refused = true; }
        check("an unknown chat is refused", refused);
        org.junit.jupiter.api.Assertions.assertAll(RESULTS);
    }
}
