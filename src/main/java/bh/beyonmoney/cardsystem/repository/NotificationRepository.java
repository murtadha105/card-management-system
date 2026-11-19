package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.Notification;
import bh.beyonmoney.cardsystem.staff.NotificationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {

    /** The newest lines of one staff member, for the bell list. */
    List<Notification> findTop15ByRecipientIdAndClearedFalseOrderByCreatedAtDescIdDesc(UUID recipientId);

    long countByRecipientIdAndSeenFalseAndClearedFalse(UUID recipientId);

    /** The same event is never written twice to the same person. */
    boolean existsByRecipientIdAndTypeAndMessage(UUID recipientId, NotificationType type, String message);

    /** Hides every line of one staff member (the "Clear all" button). The rows stay so the feeder does not write them again. */
    @Modifying
    @Query("update Notification n set n.cleared = true, n.seen = true, n.readAt = coalesce(n.readAt, :now) where n.recipientId = :recipientId and n.cleared = false")
    int clearAll(@Param("recipientId") UUID recipientId, @Param("now") LocalDateTime now);

    @Modifying
    @Query("update Notification n set n.seen = true, n.readAt = :now where n.recipientId = :recipientId and n.seen = false")
    int markAllRead(@Param("recipientId") UUID recipientId, @Param("now") LocalDateTime now);
}
