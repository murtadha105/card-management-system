package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.ChatDocument;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ChatDocumentRepository extends Repository<ChatDocument, UUID> {

    ChatDocument saveAndFlush(ChatDocument document);

    Optional<ChatDocument> findById(UUID id);

    List<ChatDocument> findByChatIdOrderByUploadedAtAscIdAsc(UUID chatId);

    List<ChatDocument> findByRequestIdOrderByUploadedAtAscIdAsc(UUID requestId);

    long countByChatId(UUID chatId);

    /** Photos older than the keeping time. */
    List<ChatDocument> findByUploadedAtBefore(LocalDateTime cutoff);

    void delete(ChatDocument document);

    /** Attaches a photo of this chat to a request, once: a photo that is already attached is left as it is. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("update ChatDocument d set d.requestId = :requestId "
            + "where d.id = :id and d.chatId = :chatId and d.requestId is null")
    int attach(@Param("id") UUID id, @Param("chatId") UUID chatId, @Param("requestId") UUID requestId);
}
