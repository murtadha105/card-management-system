package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.Wallet;
import org.springframework.data.repository.Repository;

import java.util.List;

public interface WalletRepository extends Repository<Wallet, Long>
{

    List<Wallet> findByCustomerId(Long customerId);
}