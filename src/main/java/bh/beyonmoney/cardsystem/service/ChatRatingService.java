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
        return endedAfterBeingAccepted(chat) && !ratings.existsByChatId(chat.getId());
    }

    /** A rejected chat also has an agent and an end time, but no agent ever accepted it, so there is nothing to rate. */
    private boolean endedAfterBeingAccepted(ChatSession chat) {
        return chat.getStatus() == ChatStatus.ENDED && chat.getAcceptedAt() != null;
    }

    /**
     * Saves the answer to "Was your problem solved?". The permission to be contacted counts only after a thumbs
     * down: a customer whose problem was solved is never marked as one to contact.
     */
    @Transactional
    public void rate(String chatNumber, boolean solved, String comment, boolean contactOk) {
        String cleanComment = comment == null ? "" : comment.replace("\r\n", "\n").trim();
        if (cleanComment.length() > 500) {
            throw new IllegalArgumentException("The comment can have up to 500 characters");
        }
        ChatSession chat = chats.findByChatNumber(chatNumber == null ? "" : chatNumber.trim()).orElse(null);
        if (chat == null || !endedAfterBeingAccepted(chat)) {
            throw new IllegalArgumentException("This chat cannot be rated");
        }
        if (ratings.existsByChatId(chat.getId())) {
            throw new IllegalArgumentException("This chat was already rated");
        }
        try {
            ratings.saveAndFlush(new ChatRating(chat.getId(), solved, cleanComment.isEmpty() ? null : cleanComment,
                    contactOk && !solved));
        } catch (DataIntegrityViolationException e) {
            // Two submits at the same moment: the database allows one rating per chat.
            throw new IllegalArgumentException("This chat was already rated");
        }
    }
}
