package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CardTransactionRepository extends Repository<CardTransaction, Long> {

    List<CardTransaction> findTop10ByCardIdOrderByOccurredAtDesc(Long cardId);

    boolean existsByTxReference(String txReference);

    CardTransaction save(CardTransaction transaction);

    Optional<CardTransaction> findById(Long id);

    Optional<CardTransaction> findByTxReference(String txReference);

    /** True when the same card paid the same merchant the same amount after the given time. */
    boolean existsByCardIdAndTxTypeAndMerchantAndAmountAndOccurredAtAfter(
            Long cardId, TxType txType, String merchant, BigDecimal amount, LocalDateTime since);

    /** Changes the status only when it is still the expected one. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE card_transaction SET status = :to WHERE id = :id AND status = :from", nativeQuery = true)
    int changeStatus(@Param("id") Long id, @Param("from") String from, @Param("to") String to);

    /** Transactions of one type and result after a given time (the window of a rule). */
    List<CardTransaction> findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(
            Long cardId, TxType txType, TxStatus status, LocalDateTime since);
}