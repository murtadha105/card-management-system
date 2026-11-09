package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.Card;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

import java.util.List;

public interface CardRepository extends Repository<Card, Long> {

    List<Card> findByCustomerId(Long customerId);

    List<Card> findAll();

    boolean existsByCardRef(String cardRef);
    Optional<Card> findByCardRef(String cardRef);

    /** Locks the card row until the transaction ends, so two withdrawals cannot pass the daily limit together. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Card c where c.cardRef = :cardRef")
    Optional<Card> findByCardRefForUpdate(@Param("cardRef") String cardRef);

    Optional<Card>findById(Long Id);

    Card saveAndFlush(Card card);

    @Modifying
    @Query(value = "UPDATE card SET status = 'REPLACED', replaced_by_id = :newId "
            + "WHERE id = :id AND status = 'CLOSED' AND replaced_by_id IS NULL", nativeQuery = true)
    int markReplaced(@Param("id") Long id, @Param("newId") Long newId);

    @Modifying
    @Query(value = "UPDATE card SET status = :to WHERE id = :id AND status = :from", nativeQuery = true)
    int changeStatus(@Param("id") Long id,
                     @Param("from") String from,
                     @Param("to") String to);
}