package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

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

public interface CardRequestRepository extends Repository<CardRequest, UUID> {

    CardRequest saveAndFlush(CardRequest request);

    Optional<CardRequest> findByRequestNo(String requestNo);

    /** The requests created in some chats (the ratings pages find the service of a rated chat). */
    List<CardRequest> findByChatIdIn(java.util.Collection<UUID> chatIds);

    /** The Operations dashboard: requests created since a moment, and requests in some statuses (the open ones). */
    List<CardRequest> findByCreatedAtGreaterThanEqual(java.time.LocalDateTime since);

    List<CardRequest> findByStatusIn(java.util.Collection<RequestStatus> statuses);

    /** True while a refund request for this held payment is still open. */
    boolean existsByHeldPaymentIdAndStatusIn(UUID heldPaymentId, java.util.Collection<RequestStatus> statuses);

    List<CardRequest> findByChatIdOrderByCreatedAtDesc(UUID chatId);

    List<CardRequest> findByOwnerTeamAndStatusOrderByCreatedAtAsc(RequestTeam ownerTeam, RequestStatus status);

    List<CardRequest> findByOwnerTeamOrderByCreatedAtDesc(RequestTeam ownerTeam);


    List<CardRequest> findByCustomerIdOrderByCreatedAtDesc(UUID customerId);
    List<CardRequest> findByCreatedByOrderByCreatedAtDesc(UUID createdBy);

    @Modifying
    @Query("update CardRequest r set r.status = :to, r.decidedBy = :staffId "
            + "where r.id = :id and r.status = :from and r.ownerTeam = :team")
    int claim(@Param("id") UUID id,
              @Param("staffId") UUID staffId,
              @Param("team") RequestTeam team,
              @Param("from") RequestStatus from,
              @Param("to") RequestStatus to);

    /**
     * Gives a request that a colleague opened back to the team. It succeeds only while the request is still in
     * review with that same colleague, so it can never undo a decision taken a moment earlier.
     */
    @Modifying
    @Query("update CardRequest r set r.status = :to, r.decidedBy = null "
            + "where r.id = :id and r.status = :from and r.ownerTeam = :team and r.decidedBy = :owner")
    int release(@Param("id") UUID id,
                @Param("team") RequestTeam team,
                @Param("owner") UUID owner,
                @Param("from") RequestStatus from,
                @Param("to") RequestStatus to);

    /** The requests of a card that are in one of these statuses (used to keep one open request per card). */
    List<CardRequest> findByCardIdAndStatusIn(UUID cardId, java.util.Collection<RequestStatus> statuses);

    /**
     * Closes an open request that a newer request for the same card has made pointless. It succeeds only while the
     * request is still pending or in review, so it can never undo a decision taken a moment earlier. Nobody decides
     * it, so the decided-by column stays empty.
     */
    @Modifying
    @Query("update CardRequest r set r.status = :to, r.decisionReason = :reason, r.decidedAt = :now, r.decidedBy = null "
            + "where r.id = :id and r.status in :open")
    int supersede(@Param("id") UUID id,
                  @Param("open") java.util.Collection<RequestStatus> open,
                  @Param("to") RequestStatus to,
                  @Param("reason") String reason,
                  @Param("now") LocalDateTime now);

    /** The employee who decides may choose why the card is replaced (it decides the fee). */
    @Modifying
    @Query("update CardRequest r set r.reasonCategory = :category where r.id = :id")
    int setCategory(@Param("id") UUID id, @Param("category") ReplaceReason category);

    @Modifying
    @Query("update CardRequest r set r.status = :to, r.decisionReason = :reason, r.decidedAt = :now "
            + "where r.id = :id and r.status = :from and r.decidedBy = :staffId")
    int decide(@Param("id") UUID id,
               @Param("staffId") UUID staffId,
               @Param("from") RequestStatus from,
               @Param("to") RequestStatus to,
               @Param("reason") String reason,
               @Param("now") LocalDateTime now);

    /** For a request waiting for the balance: anyone in the team may finish it, and only the first one succeeds. */
    @Modifying
    @Query("update CardRequest r set r.status = :to, r.decidedBy = :staffId, r.decisionReason = :reason, r.decidedAt = :now "
            + "where r.id = :id and r.status = :from")
    int decideForTeam(@Param("id") UUID id,
                      @Param("staffId") UUID staffId,
                      @Param("from") RequestStatus from,
                      @Param("to") RequestStatus to,
                      @Param("reason") String reason,
                      @Param("now") LocalDateTime now);

    Optional<CardRequest> findById(UUID id);

    /** True when the request is in review and was opened by this employee (read from the database, not from memory). */
    boolean existsByIdAndStatusAndDecidedBy(UUID id, RequestStatus status, UUID decidedBy);
}
