package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.ChatRatingRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.staff.AuditAction;
import bh.beyonmoney.cardsystem.staff.ChatRating;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * The follow-up of a customer who said "not solved" and agreed to be contacted. The Operations manager contacts the
 * customer outside the system and marks it here, so the list shows who is still waiting. Every mark is written to the
 * audit log.
 */
@Service
public class RatingFollowUpService {

    private final ChatSessionRepository chats;
    private final ChatRatingRepository ratings;
    private final AuditService audit;

    public RatingFollowUpService(ChatSessionRepository chats, ChatRatingRepository ratings, AuditService audit) {
        this.chats = chats;
        this.ratings = ratings;
        this.audit = audit;
    }

    /** Marking twice changes nothing and writes nothing. */
    @Transactional
    public void markContacted(String chatNumber) {
        ChatSession chat = chats.findByChatNumber(chatNumber == null ? "" : chatNumber.trim())
                .orElseThrow(() -> new IllegalArgumentException("This chat was not found"));
        ChatRating rating = ratings.findByChatId(chat.getId())
                .orElseThrow(() -> new IllegalArgumentException("This chat has no answer"));
        if (rating.isSolved() || !rating.isContactOk()) {
            throw new IllegalArgumentException("This customer did not ask to be contacted");
        }
        if (rating.getContactedAt() != null) {
            return;
        }
        rating.markContacted(LocalDateTime.now());
        audit.logCurrentUser(AuditAction.RATING_FOLLOWED_UP,
                "Contacted the customer of chat " + chat.getChatNumber() + " about a not-solved answer",
                AuditContext.of(chat.getCustomerId(), null, null, chat.getId()));
    }
}
