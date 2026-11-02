package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.Wallet;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface WalletRepository extends Repository<Wallet, Long>
{

    List<Wallet> findByCustomerId(Long customerId);

    Optional<Wallet> findById(Long id);

    /** Takes the fee only when the wallet still covers it, so two clicks can never overdraw it. */
    @Modifying
    @Query(value = "UPDATE wallet SET balance = balance - :amount WHERE id = :id AND balance >= :amount",
            nativeQuery = true)
    int charge(@Param("id") Long id, @Param("amount") BigDecimal amount);

    /** Puts money back, for a payment that did not reach the merchant. */
    @Modifying
    @Query(value = "UPDATE wallet SET balance = balance + :amount WHERE id = :id", nativeQuery = true)
    int credit(@Param("id") Long id, @Param("amount") BigDecimal amount);
}