package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.PinAttempt;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;

public interface PinAttemptRepository extends Repository<PinAttempt, Long> {

    PinAttempt save(PinAttempt attempt);

    /** Wrong attempts of one card after the given time (the start of the rule window). */
    long countByCardIdAndCorrectFalseAndAttemptedAtAfter(Long cardId, LocalDateTime since);

    /** Used only by the demo simulator to start a card again from zero. */
    long deleteByCardId(Long cardId);
}
