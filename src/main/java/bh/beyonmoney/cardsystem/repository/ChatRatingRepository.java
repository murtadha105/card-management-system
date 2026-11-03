package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.ChatRating;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;
import java.util.List;

public interface ChatRatingRepository extends Repository<ChatRating, Long> {

    ChatRating saveAndFlush(ChatRating rating);

    boolean existsByChatId(Long chatId);

    /** The ratings given on some chats (the Agent activity page). */
    List<ChatRating> findByChatIdIn(java.util.Collection<Long> chatIds);

    /** The ratings given from one moment up to (not including) another, for the ratings pages. */
    List<ChatRating> findByRatedAtGreaterThanEqualAndRatedAtLessThan(LocalDateTime from, LocalDateTime to);
}
