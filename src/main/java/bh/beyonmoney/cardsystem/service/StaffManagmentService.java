package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.StaffAccount;

import bh.beyonmoney.cardsystem.staff.AccountStatus;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;


import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffManagmentService {

    private final StaffAccountRepository repository;
    public StaffManagmentService(StaffAccountRepository repository)
    {
        this.repository = repository;
    }
    @Transactional
    public void disable(Long id, String currentEmail)
    {   StaffAccount staff = repository.findById(id).orElseThrow();
        if(staff.getEmail().equals(currentEmail))
        {throw new IllegalArgumentException("You cannot disable your own account");

        }
        if (staff.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active accounts can be disabled");
        }
        staff.setStatus(AccountStatus.DISABLED);
        repository.save(staff);
    }

    @Transactional
    public void enable(Long id)
    {
        StaffAccount staff = repository.findById(id).orElseThrow();
        if(staff.getStatus() != AccountStatus.DISABLED)
        {
            throw new IllegalArgumentException("Only disabled accounts can be enabled");
        }
        staff.setStatus(AccountStatus.ACTIVE);
        staff.setFailedAttempts(0);
        staff.setFirstFailedAt(null);
        repository.save(staff);
    }
}
