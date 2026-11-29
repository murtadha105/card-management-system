package bh.beyonmoney.cardsystem.service;

import static bh.beyonmoney.cardsystem.TestIds.uid;

import bh.beyonmoney.cardsystem.repository.*;
import bh.beyonmoney.cardsystem.staff.*;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The permission to be contacted is kept only after a thumbs down. A customer whose problem was solved is never
 * marked as one to contact, even if the box was ticked or a comment was written.
 */
class ChatRatingContactTest {

    private ChatRatingRepository ratings;
    private ChatRatingService service;

    private void build() {
        ratings = mock(ChatRatingRepository.class);
        ChatSessionRepository chats = mock(ChatSessionRepository.class);
        ChatSession chat = mock(ChatSession.class);
        when(chat.getId()).thenReturn(uid(5));
        when(chat.getStatus()).thenReturn(ChatStatus.ENDED);
        when(chat.getAcceptedAt()).thenReturn(LocalDateTime.of(2026, 11, 20, 10, 0));
        when(chats.findByChatNumber(anyString())).thenReturn(Optional.of(chat));
        when(ratings.existsByChatId(any())).thenReturn(false);
        service = new ChatRatingService(chats, ratings);
    }

    private boolean saved(boolean solved, String comment, boolean contactOk) {
        build();
        service.rate("CHT-1", solved, comment, contactOk);
        ArgumentCaptor<ChatRating> saved = ArgumentCaptor.forClass(ChatRating.class);
        verify(ratings).saveAndFlush(saved.capture());
        return saved.getValue().isContactOk();
    }

    @Test
    @DisplayName("Thumbs down with the permission: the customer can be contacted")
    void thumbsDownAgrees() { assertEquals(true, saved(false, null, true)); }

    @Test
    @DisplayName("Thumbs up with a comment: never marked as one to contact, even if the box was ticked")
    void thumbsUpWithCommentNever() { assertEquals(false, saved(true, "Please add a dark mode", true)); }

    @Test
    @DisplayName("Thumbs up without a comment: never marked as one to contact")
    void thumbsUpWithoutCommentNever() { assertEquals(false, saved(true, "  ", true)); }

    @Test
    @DisplayName("Without the permission nobody is marked as one to contact")
    void noPermission() { assertEquals(false, saved(false, "Not solved", false)); }
}
