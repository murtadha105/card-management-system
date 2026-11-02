package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.ChatRatingRepository;
import bh.beyonmoney.cardsystem.repository.ChatSessionRepository;
import bh.beyonmoney.cardsystem.staff.ChatRating;
import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The optional rating a customer gives after a chat with an agent. It is anonymous to the agent: only the
 * Operations Manager reads it. A chat can be rated once, and only after it ended with an agent.
 */
@Service
public class ChatRatingService {

    private final ChatSessionRepository chats;
    private final ChatRatingRepository ratings;

    public ChatRatingService(ChatSessionRepository chats, ChatRatingRepository ratings) {
        this.chats = chats;
        this.ratings = ratings;
    }

    /** True when the chat page should offer the rating form. */
    @Transactional(readOnly = true)
    public boolean canRate(ChatSession chat) {
        return chat.getStatus() == ChatStatus.ENDED && chat.getAgentId() != null && !ratings.existsByChatId(chat.getId());
    }

    @Transactional
    public void rate(String chatNumber, int stars, String comment) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("Choose from 1 to 5 stars");
        }
        String cleanComment = comment == null ? "" : comment.trim();
        if (cleanComment.length() > 500) {
            throw new IllegalArgumentException("The comment can have up to 500 characters");
        }
        ChatSession chat = chats.findByChatNumber(chatNumber == null ? "" : chatNumber.trim()).orElse(null);
        if (chat == null || chat.getStatus() != ChatStatus.ENDED || chat.getAgentId() == null) {
            throw new IllegalArgumentException("This chat cannot be rated");
        }
        if (ratings.existsByChatId(chat.getId())) {
            throw new IllegalArgumentException("This chat was already rated");
        }
        try {
            ratings.saveAndFlush(new ChatRating(chat.getId(), stars, cleanComment.isEmpty() ? null : cleanComment));
        } catch (DataIntegrityViolationException e) {
            // Two submits at the same moment: the database allows one rating per chat.
            throw new IllegalArgumentException("This chat was already rated");
        }
    }
}
