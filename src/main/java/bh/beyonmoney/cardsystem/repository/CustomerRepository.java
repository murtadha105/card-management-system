package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.Customer;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

public interface CustomerRepository extends Repository<Customer, UUID> {

    Optional<Customer> findById(UUID id);

    Optional<Customer> findByCustomerRef(String customerRef);

    Optional<Customer> findByCpr(String cpr);

    Optional<Customer> findByMobile(String mobile);

    List<Customer> findByFullNameContainingIgnoreCase(String namePart);
}