package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.HeldPayment;
import bh.beyonmoney.cardsystem.staff.HeldPaymentStatus;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface HeldPaymentRepository extends Repository<HeldPayment, UUID> {

    HeldPayment save(HeldPayment held);

    Optional<HeldPayment> findById(UUID id);

    Optional<HeldPayment> findByTransactionId(UUID transactionId);

    /** The Cards team refunds a payment that was not returned. Only once: a second call finds it already moved. */
    @Modifying
    @Query(value = "UPDATE held_payment SET status = 'REFUNDED' "
            + "WHERE id = :id AND status = 'NEEDS_REVIEW'", nativeQuery = true)
    int markRefunded(@Param("id") UUID id);

    /** The held payments whose return time has come. */
    List<HeldPayment> findByStatusAndReleaseDueAtLessThanEqual(HeldPaymentStatus status, LocalDateTime time);

    /** Moves a payment out of HOLD once. A second caller finds it already moved and gets 0. */
    @Modifying
    @Query(value = "UPDATE held_payment SET status = 'RELEASED', released_at = :now "
            + "WHERE id = :id AND status = 'HOLD'", nativeQuery = true)
    int markReleased(@Param("id") UUID id, @Param("now") LocalDateTime now);

    @Modifying
    @Query(value = "UPDATE held_payment SET status = 'NEEDS_REVIEW' "
            + "WHERE id = :id AND status = 'HOLD'", nativeQuery = true)
    int markNeedsReview(@Param("id") UUID id);

    /** The held payments of one card, newest first (the demo merchant page shows them). */
    @Query("select h from HeldPayment h where h.transactionId in "
            + "(select t.id from CardTransaction t where t.cardId = :cardId) order by h.heldAt desc")
    List<HeldPayment> findForCard(@Param("cardId") UUID cardId);

    /** The refund transaction must be saved first, because refund_tx_id points at it. */
    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE held_payment SET refund_tx_id = :refundTxId WHERE id = :id", nativeQuery = true)
    int linkRefund(@Param("id") UUID id, @Param("refundTxId") UUID refundTxId);
}
