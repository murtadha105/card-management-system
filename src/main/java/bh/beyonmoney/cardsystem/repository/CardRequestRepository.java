package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.CardRequest;
import bh.beyonmoney.cardsystem.staff.ReplaceReason;
import bh.beyonmoney.cardsystem.staff.RequestStatus;
import bh.beyonmoney.cardsystem.staff.RequestTeam;
import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface CardRequestRepository extends Repository<CardRequest, Long> {

    CardRequest saveAndFlush(CardRequest request);

    Optional<CardRequest> findByRequestNo(String requestNo);

    /** The requests created in some chats (the ratings pages find the service of a rated chat). */
    List<CardRequest> findByChatIdIn(java.util.Collection<Long> chatIds);

    /** The Operations dashboard: requests created since a moment, and requests in some statuses (the open ones). */
    List<CardRequest> findByCreatedAtGreaterThanEqual(java.time.LocalDateTime since);

    List<CardRequest> findByStatusIn(java.util.Collection<RequestStatus> statuses);

    /** True while a refund request for this held payment is still open. */
    boolean existsByHeldPaymentIdAndStatusIn(Long heldPaymentId, java.util.Collection<RequestStatus> statuses);

    List<CardRequest> findByChatIdOrderByCreatedAtDesc(Long chatId);

    List<CardRequest> findByOwnerTeamAndStatusOrderByCreatedAtAsc(RequestTeam ownerTeam, RequestStatus status);

    List<CardRequest> findByOwnerTeamOrderByCreatedAtDesc(RequestTeam ownerTeam);


    List<CardRequest> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<CardRequest> findByCreatedByOrderByCreatedAtDesc(Long createdBy);

    @Modifying
    @Query("update CardRequest r set r.status = :to, r.decidedBy = :staffId "
            + "where r.id = :id and r.status = :from and r.ownerTeam = :team")
    int claim(@Param("id") Long id,
              @Param("staffId") Long staffId,
              @Param("team") RequestTeam team,
              @Param("from") RequestStatus from,
              @Param("to") RequestStatus to);

    /** The employee who decides may choose why the card is replaced (it decides the fee). */
    @Modifying
    @Query("update CardRequest r set r.reasonCategory = :category where r.id = :id")
    int setCategory(@Param("id") Long id, @Param("category") ReplaceReason category);

    @Modifying
    @Query("update CardRequest r set r.status = :to, r.decisionReason = :reason, r.decidedAt = :now "
            + "where r.id = :id and r.status = :from and r.decidedBy = :staffId")
    int decide(@Param("id") Long id,
               @Param("staffId") Long staffId,
               @Param("from") RequestStatus from,
               @Param("to") RequestStatus to,
               @Param("reason") String reason,
               @Param("now") LocalDateTime now);

}
