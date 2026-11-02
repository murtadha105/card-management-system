package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.ChatSession;
import bh.beyonmoney.cardsystem.staff.ChatStatus;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface ChatSessionRepository extends Repository<ChatSession, Long> {

    ChatSession save(ChatSession chat);

    ChatSession saveAndFlush(ChatSession chat);

    Optional<ChatSession> findById(Long id);

    Optional<ChatSession> findByChatNumber(String chatNumber);

    List<ChatSession> findByStatusOrderByStartedAtAsc(ChatStatus status);

    List<ChatSession> findByStatusAndAgentIdOrderByAcceptedAtAsc(ChatStatus status, Long agentId);

    List<ChatSession> findTop50ByStatusAndAgentIdOrderByEndedAtDesc(ChatStatus status, Long agentId);

    long countByStatus(ChatStatus status);

    /** The ratings pages: the chats behind some ratings, and the chats that ended in a period. */
    List<ChatSession> findByIdIn(java.util.Collection<Long> ids);

    List<ChatSession> findByStatusAndEndedAtGreaterThanEqualAndEndedAtLessThan(
            ChatStatus status, LocalDateTime from, LocalDateTime to);

    @Modifying
    @Query("update ChatSession c set c.status = :to, c.agentId = :agentId, c.acceptedAt = :now "
         + "where c.id = :id and c.status = :from")
    int accept(@Param("id") Long id,
               @Param("agentId") Long agentId,
               @Param("from") ChatStatus from,
               @Param("to") ChatStatus to,
               @Param("now") LocalDateTime now);

    @Modifying
    @Query("update ChatSession c set c.status = :to, c.agentId = :agentId, c.endedAt = :now "
         + "where c.id = :id and c.status = :from")
    int reject(@Param("id") Long id,
               @Param("agentId") Long agentId,
               @Param("from") ChatStatus from,
               @Param("to") ChatStatus to,
               @Param("now") LocalDateTime now);

    @Modifying
    @Query("update ChatSession c set c.status = :to, c.endedAt = :now "
         + "where c.id = :id and c.agentId = :agentId and c.status = :from")
    int end(@Param("id") Long id,
            @Param("agentId") Long agentId,
            @Param("from") ChatStatus from,
            @Param("to") ChatStatus to,
            @Param("now") LocalDateTime now);
}