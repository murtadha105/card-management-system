package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.ChatMessage;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface ChatMessageRepository extends Repository<ChatMessage, Long> {

    ChatMessage save(ChatMessage message);

    List<ChatMessage> findByChatIdOrderBySentAtAscIdAsc(UUID chatId);
}
