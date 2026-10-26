package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.Card;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface CardRepository extends Repository<Card, Long> {

    List<Card> findByCustomerId(Long customerId);

    boolean existsByCardRef(String cardRef);
}