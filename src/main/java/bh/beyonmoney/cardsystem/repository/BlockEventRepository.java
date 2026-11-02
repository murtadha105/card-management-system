package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.BlockEvent;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface BlockEventRepository extends Repository<BlockEvent, Long> {

    BlockEvent save(BlockEvent event);

    List<BlockEvent> findByCardIdOrderByBlockedAtDesc(Long cardId);

    List<BlockEvent> findByBlockedAtGreaterThanEqual(java.time.LocalDateTime since);
}
