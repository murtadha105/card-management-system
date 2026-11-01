package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.staff.StaffAccount;

import bh.beyonmoney.cardsystem.staff.AccountStatus;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;

import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
public class StaffUserDetailsService implements UserDetailsService {
    private final StaffAccountRepository repository;

    public StaffUserDetailsService(StaffAccountRepository repository) {
        this.repository = repository;
    }

    @Override
    public UserDetails loadUserByUsername(String email)
            throws UsernameNotFoundException {
        StaffAccount staff = repository.findByEmail(email)
                .orElseThrow(() ->new UsernameNotFoundException("No staff with email "+email));
   return User.withUsername(staff.getEmail()).password(staff.getPasswordHash()).roles(staff.getRole().name())
           .disabled(staff.getStatus()==AccountStatus.DISABLED ||staff.getStatus()==AccountStatus.PENDING)
           .accountLocked(staff.getStatus()==AccountStatus.LOCKED).build();
    }
}