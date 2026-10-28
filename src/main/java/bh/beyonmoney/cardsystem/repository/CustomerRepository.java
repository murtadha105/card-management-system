package bh.beyonmoney.cardsystem.repository;

import bh.beyonmoney.cardsystem.staff.Customer;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends Repository<Customer, Long> {

    Optional<Customer> findById(Long id);

    Optional<Customer> findByCustomerRef(String customerRef);

    Optional<Customer> findByCpr(String cpr);

    Optional<Customer> findByMobile(String mobile);

    List<Customer> findByFullNameContainingIgnoreCase(String namePart);
}