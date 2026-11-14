package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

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

public interface CardTransactionRepository extends Repository<CardTransaction, UUID> {

    List<CardTransaction> findTop10ByCardIdOrderByOccurredAtDesc(UUID cardId);

    /** Every transaction of a wallet, the newest first: all its cards count (a replacement card uses the same wallet). */
    @Query("select t from CardTransaction t where t.cardId in (select c.id from Card c where c.walletId = :walletId) "
            + "order by t.occurredAt desc, t.id desc")
    List<CardTransaction> findByWalletNewestFirst(@Param("walletId") UUID walletId);

    /** The history the support agent sees for one card. */
    List<CardTransaction> findTop100ByCardIdOrderByOccurredAtDesc(UUID cardId);

    /** The payments of the card that are still held or wait for a review, however old they are. */
    List<CardTransaction> findByCardIdAndStatusInOrderByOccurredAtDesc(UUID cardId, java.util.Collection<TxStatus> statuses);

    boolean existsByTxReference(String txReference);

    CardTransaction save(CardTransaction transaction);

    Optional<CardTransaction> findById(UUID id);

    Optional<CardTransaction> findByTxReference(String txReference);

    /** True when the same card paid the same merchant the same amount after the given time. */
    boolean existsByCardIdAndTxTypeAndMerchantAndAmountAndOccurredAtAfter(
            UUID cardId, TxType txType, String merchant, BigDecimal amount, LocalDateTime since);

    /** Changes the status only when it is still the expected one. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE card_transaction SET status = :to WHERE id = :id AND status = :from", nativeQuery = true)
    int changeStatus(@Param("id") UUID id, @Param("from") String from, @Param("to") String to);

    /** Transactions of one type and result after a given time (the window of a rule). */
    List<CardTransaction> findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(
            UUID cardId, TxType txType, TxStatus status, LocalDateTime since);

    /**
     * What counts against the daily card limit: ATM cash taken and purchases whose money is still out
     * (paid, held or waiting for a refund). A payment that came back no longer counts, and fees never do.
     */
    @Query(value = "SELECT COALESCE(SUM(amount), 0) FROM card_transaction "
            + "WHERE card_id = :cardId AND occurred_at >= :since "
            + "AND ((tx_type = 'ATM_WITHDRAWAL' AND status = 'SUCCESSFUL') "
            + "OR (tx_type = 'PURCHASE' AND status IN ('SUCCESSFUL', 'HOLD', 'NEEDS_REVIEW')))", nativeQuery = true)
    BigDecimal sumSpentSince(@Param("cardId") UUID cardId, @Param("since") LocalDateTime since);

    /** The total of one type and result after a given time, zero when there is none. */
    @Query("select coalesce(sum(t.amount), 0) from CardTransaction t "
            + "where t.cardId = :cardId and t.txType = :txType and t.status = :status and t.occurredAt >= :since")
    BigDecimal sumAmountSince(@Param("cardId") UUID cardId,
                              @Param("txType") TxType txType,
                              @Param("status") TxStatus status,
                              @Param("since") LocalDateTime since);
}