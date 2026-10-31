package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.CardTransaction;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface CardTransactionRepository extends Repository<CardTransaction, Long> {

    List<CardTransaction> findTop10ByCardIdOrderByOccurredAtDesc(Long cardId);

    boolean existsByTxReference(String txReference);

    CardTransaction save(CardTransaction transaction);
}