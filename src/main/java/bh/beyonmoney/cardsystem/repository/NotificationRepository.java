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
    List<Notification> findTop15ByRecipientIdOrderByCreatedAtDescIdDesc(UUID recipientId);

    long countByRecipientIdAndSeenFalse(UUID recipientId);

    /** The same event is never written twice to the same person. */
    boolean existsByRecipientIdAndTypeAndMessage(UUID recipientId, NotificationType type, String message);

    /** Removes every line of one staff member (the "Clear all" button). Notifications are not audit data. */
    @Modifying
    @Query("delete from Notification n where n.recipientId = :recipientId")
    int clearAll(@Param("recipientId") UUID recipientId);

    @Modifying
    @Query("update Notification n set n.seen = true, n.readAt = :now where n.recipientId = :recipientId and n.seen = false")
    int markAllRead(@Param("recipientId") UUID recipientId, @Param("now") LocalDateTime now);
}
