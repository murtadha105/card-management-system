package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.AuditLog;
import org.springframework.data.repository.Repository;
import java.util.List;
import java.util.Optional;

public interface AuditLogRepository extends Repository<AuditLog, Long> {
    AuditLog save(AuditLog auditLog);
    List<AuditLog> findTop100ByOrderByIdDesc();
    List<AuditLog> findTop100ByStaffIdOrderByIdDesc(UUID staffId);
    List<AuditLog> findTop100ByStaffIdIsNullOrderByIdDesc();
    Optional<AuditLog> findFirstByStaffIdOrderByIdDesc(UUID staffId);

    /**
     * The audit search of the Operations Manager. Each filter has an "all" switch instead of a null value,
     * so the query never has to compare a parameter with null.
     */
    @org.springframework.data.jpa.repository.Query("select a from AuditLog a "
            + "where a.createdAt >= :from and a.createdAt < :to "
            + "and (:allStaff = true or a.staffId = :staffId) "
            + "and (:allActions = true or a.action = :action) "
            + "and (:allCustomers = true or a.customerId = :customerId) "
            + "and (:allCards = true or a.cardId = :cardId) "
            + "and (:onlySystem = false or a.staffId is null) "
            + "order by a.id desc")
    List<AuditLog> search(@org.springframework.data.repository.query.Param("from") java.time.LocalDateTime from,
                          @org.springframework.data.repository.query.Param("to") java.time.LocalDateTime to,
                          @org.springframework.data.repository.query.Param("allStaff") boolean allStaff,
                          @org.springframework.data.repository.query.Param("staffId") UUID staffId,
                          @org.springframework.data.repository.query.Param("allActions") boolean allActions,
                          @org.springframework.data.repository.query.Param("action") String action,
                          @org.springframework.data.repository.query.Param("allCustomers") boolean allCustomers,
                          @org.springframework.data.repository.query.Param("customerId") UUID customerId,
                          @org.springframework.data.repository.query.Param("allCards") boolean allCards,
                          @org.springframework.data.repository.query.Param("cardId") UUID cardId,
                          @org.springframework.data.repository.query.Param("onlySystem") boolean onlySystem,
                          org.springframework.data.domain.Pageable page);

    /** The lines of one action that belong to some chats (the ratings pages find the emergency freezes). */
    List<AuditLog> findByActionAndChatIdIn(String action, java.util.Collection<UUID> chatIds);

    /** How many times an action was logged since a moment (for example the emergency freezes). */
    long countByActionAndCreatedAtGreaterThanEqual(String action, java.time.LocalDateTime since);

    List<AuditLog> findByActionAndCreatedAtGreaterThanEqual(String action, java.time.LocalDateTime since);
}
