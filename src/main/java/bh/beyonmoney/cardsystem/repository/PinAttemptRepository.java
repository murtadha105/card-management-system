package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.PinAttempt;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

public interface PinAttemptRepository extends Repository<PinAttempt, Long> {

    PinAttempt save(PinAttempt attempt);

    /** Wrong attempts of one card after the given time (the start of the rule window). */
    long countByCardIdAndCorrectFalseAndAttemptedAtAfter(UUID cardId, LocalDateTime since);

    /** The last correct PIN of one card, which restarts the count of wrong attempts. */
    Optional<PinAttempt> findTopByCardIdAndCorrectTrueOrderByAttemptedAtDesc(UUID cardId);

}
