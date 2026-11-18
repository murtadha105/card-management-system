package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.data.jpa.repository.JpaRepository;
//this is the package for import crud
import java.util.Optional;
// when we search about email for users if it not found will return empty not error
public interface StaffAccountRepository extends JpaRepository<StaffAccount,UUID> {
Optional<StaffAccount> findByEmail(String email);
Optional<StaffAccount>findByPhone(String phone);

    java.util.List<StaffAccount> findByRoleAndStatus(bh.beyonmoney.cardsystem.staff.Role role, bh.beyonmoney.cardsystem.staff.AccountStatus status);
}
