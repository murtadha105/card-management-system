package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.CardTransaction;
import bh.beyonmoney.cardsystem.staff.TxStatus;
import bh.beyonmoney.cardsystem.staff.TxType;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;
import java.util.List;

public interface CardTransactionRepository extends Repository<CardTransaction, Long> {

    List<CardTransaction> findTop10ByCardIdOrderByOccurredAtDesc(Long cardId);

    boolean existsByTxReference(String txReference);

    CardTransaction save(CardTransaction transaction);

    /** Transactions of one type and result after a given time (the window of a rule). */
    List<CardTransaction> findByCardIdAndTxTypeAndStatusAndOccurredAtAfter(
            Long cardId, TxType txType, TxStatus status, LocalDateTime since);
}