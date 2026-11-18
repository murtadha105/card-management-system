package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ChatSessionRepository extends Repository<ChatSession, UUID> {

    ChatSession save(ChatSession chat);

    ChatSession saveAndFlush(ChatSession chat);

    Optional<ChatSession> findById(UUID id);

    Optional<ChatSession> findByChatNumber(String chatNumber);

    /** Chats in a status that started before the given moment (used to close chats that waited too long). */
    List<ChatSession> findByStatusAndStartedAtBefore(ChatStatus status, LocalDateTime cutoff);

    /** Locks the chat row until the transaction ends, so photo uploads of one chat are counted one after another. */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from ChatSession c where c.id = :id")
    Optional<ChatSession> lockById(@Param("id") UUID id);

    List<ChatSession> findByStatusOrderByStartedAtAsc(ChatStatus status);

    List<ChatSession> findByStatusAndAgentIdOrderByAcceptedAtAsc(ChatStatus status, UUID agentId);

    List<ChatSession> findTop50ByStatusAndAgentIdOrderByEndedAtDesc(ChatStatus status, UUID agentId);

    long countByStatus(ChatStatus status);

    /** The ratings pages: the chats behind some ratings, and the chats that ended in a period. */
    List<ChatSession> findByIdIn(java.util.Collection<UUID> ids);

    List<ChatSession> findByStatusAndEndedAtGreaterThanEqualAndEndedAtLessThan(
            ChatStatus status, LocalDateTime from, LocalDateTime to);

    @Modifying
    @Query("update ChatSession c set c.status = :to, c.agentId = :agentId, c.acceptedAt = :now "
         + "where c.id = :id and c.status = :from")
    int accept(@Param("id") UUID id,
               @Param("agentId") UUID agentId,
               @Param("from") ChatStatus from,
               @Param("to") ChatStatus to,
               @Param("now") LocalDateTime now);

    @Modifying
    @Query("update ChatSession c set c.status = :to, c.endedAt = :now where c.id = :id and c.status = :from")
    int cancel(@Param("id") UUID id,
               @Param("from") ChatStatus from,
               @Param("to") ChatStatus to,
               @Param("now") LocalDateTime now);

    @Modifying
    @Query("update ChatSession c set c.status = :to, c.agentId = :agentId, c.endedAt = :now "
         + "where c.id = :id and c.status = :from")
    int reject(@Param("id") UUID id,
               @Param("agentId") UUID agentId,
               @Param("from") ChatStatus from,
               @Param("to") ChatStatus to,
               @Param("now") LocalDateTime now);

    @Modifying
    @Query("update ChatSession c set c.status = :to, c.endedAt = :now "
         + "where c.id = :id and c.agentId = :agentId and c.status = :from")
    int end(@Param("id") UUID id,
            @Param("agentId") UUID agentId,
            @Param("from") ChatStatus from,
            @Param("to") ChatStatus to,
            @Param("now") LocalDateTime now);

    /** Chats of one status that started after a moment, for the bell. */
    List<ChatSession> findByStatusAndStartedAtGreaterThanEqual(ChatStatus status, LocalDateTime since);
}
