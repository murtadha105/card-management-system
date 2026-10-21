package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.StaffAccount;
import org.springframework.data.jpa.repository.JpaRepository;
//this is the package for import crud
import java.util.Optional;
// when we search about email for users if it not found will return empty not error
public interface StaffAccountRepository extends JpaRepository<StaffAccount,Long> {
Optional<StaffAccount> findByEmail(String email);
Optional<StaffAccount>findByPhone(String phone);
}
