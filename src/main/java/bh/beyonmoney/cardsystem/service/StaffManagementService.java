package bh.beyonmoney.cardsystem.service;

import bh.beyonmoney.cardsystem.repository.StaffAccountRepository;
import bh.beyonmoney.cardsystem.staff.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class StaffManagementService {

    private final StaffAccountRepository repository;
    private final PasswordEncoder encoder;
    private final TokenService tokenService;
    private final AuditService auditService;

    public StaffManagementService(StaffAccountRepository repository, PasswordEncoder encoder, TokenService tokenService, AuditService auditService)
    {
        this.repository = repository;
        this.encoder = encoder;
        this.tokenService = tokenService;
        this.auditService = auditService;
    }
    @Transactional
    public void disable(UUID id, String currentEmail)
    {   StaffAccount staff = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Staff account not found"));
        if(staff.getEmail().equals(currentEmail))
        {throw new IllegalArgumentException("You cannot disable your own account");

        }
        if (staff.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalArgumentException("Only active accounts can be disabled");
        }
        staff.setStatus(AccountStatus.DISABLED);
        repository.save(staff);
        auditService.logCurrentUser(AuditAction.STAFF_DISABLED, "Disabled " + staff.getEmail());
    }

    @Transactional
    public void enable(UUID id)
    {
        StaffAccount staff = repository.findById(id).orElseThrow(() -> new IllegalArgumentException("Staff account not found"));
        if(staff.getStatus() != AccountStatus.DISABLED)
        {
            throw new IllegalArgumentException("Only disabled accounts can be enabled");
        }
        staff.setStatus(AccountStatus.ACTIVE);
        staff.setFailedAttempts(0);
        staff.setFirstFailedAt(null);
        repository.save(staff);
        auditService.logCurrentUser(AuditAction.STAFF_ENABLED, "Enabled " + staff.getEmail());
    }
    @Transactional
    public StaffAccount create(String fullName,String email,String phone,Role role)
    {
        String cleanName = fullName == null ? "" : fullName.trim();
        if (cleanName.length() < 2 || cleanName.length() > 100) {
            throw new IllegalArgumentException("Enter the full name (2 to 100 characters)");
        }
        String cleanEmail = email.trim().toLowerCase();
        String cleanPhone = normalizePhone(phone);
        if (repository.findByPhone(cleanPhone).isPresent()) {
            throw new IllegalArgumentException("An account with this mobile number already exists");
        }
        if (role == Role.SYSTEM_ADMIN) {
            throw new IllegalArgumentException("A System Admin account cannot be created here");
        }
        if(repository.findByEmail(cleanEmail).isPresent())
        {
            throw new IllegalArgumentException("An Account with this email already exists");

        }
        if (!cleanPhone.matches("(\\+973)?[0-9]{8}")) {
            throw new IllegalArgumentException("Enter a valid mobile number, for example 33123456 or +97333123456");
        }
        StaffAccount staff = new StaffAccount(
                cleanName,
                cleanEmail,
                encoder.encode(UUID.randomUUID().toString()),
                role);
        staff.setPhone(cleanPhone);
        staff.setStatus(AccountStatus.PENDING);
        StaffAccount saved = repository.save(staff);
        auditService.logCurrentUser(AuditAction.STAFF_CREATED,
                "Created " + saved.getEmail() + " as " + saved.getRole().getLabel());
        return saved;
    }
    /** The admin changes the contact details only. Email and role stay as they were created. */
    @Transactional
    public void update(UUID id, String fullName, String phone)
    {
        StaffAccount staff = repository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Staff account not found"));
        String cleanName = fullName == null ? "" : fullName.trim();
        if (cleanName.length() < 2 || cleanName.length() > 100) {
            throw new IllegalArgumentException("Enter the full name (2 to 100 characters)");
        }
        String cleanPhone = normalizePhone(phone);
        repository.findByPhone(cleanPhone).ifPresent(other -> {
            if (!other.getId().equals(staff.getId())) {
                throw new IllegalArgumentException("An account with this mobile number already exists");
            }
        });

        List<String> changed = new ArrayList<>();
        if (!cleanName.equals(staff.getFullName())) {
            staff.setFullName(cleanName);
            changed.add("full name");
        }
        if (!cleanPhone.equals(staff.getPhone())) {
            staff.setPhone(cleanPhone);
            changed.add("mobile number");
        }
        if (changed.isEmpty()) {
            throw new IllegalArgumentException("Nothing was changed");
        }
        repository.save(staff);
        auditService.logCurrentUser(AuditAction.STAFF_UPDATED,
                "Updated " + staff.getEmail() + ": " + String.join(", ", changed));
    }

    private String normalizePhone(String phone) {
        String cleanPhone = phone == null ? "" : phone.replaceAll("[\\s-]", "");
        if (cleanPhone.startsWith("+973")) {
            cleanPhone = cleanPhone.substring(4);
        }
        if (!cleanPhone.matches("[0-9]{8}")) {
            throw new IllegalArgumentException("Enter a valid mobile number, for example 33123456 or +97333123456");
        }
        // All one digit (00000000, 11111111) is never a real mobile number.
        if (cleanPhone.matches("(\\d)\\1{7}")) {
            throw new IllegalArgumentException("Please enter a valid mobile number");
        }
        return cleanPhone;
    }

    @Transactional
    public void setPassword(String rawToken, String password, String confirm) {
        if (!password.equals(confirm)) {
            throw new IllegalArgumentException("The two passwords do not match");
        }
        if (password.length() < 8
                || !password.matches(".*[a-z].*")
                || !password.matches(".*[A-Z].*")
                || !password.matches(".*[0-9].*")
                || !password.matches(".*[^A-Za-z0-9].*")) {
            throw new IllegalArgumentException(
                    "Password needs 8+ characters with upper and lower case letters, a number and a symbol");
        }
        EmailToken token = tokenService.validate(rawToken);
        StaffAccount staff = repository.findById(token.getStaffId()).orElseThrow();
        if (staff.getStatus() == AccountStatus.DISABLED) {
            throw new IllegalArgumentException("This account is disabled. Contact the System Admin.");
        }
        // The link is used up first. If another request got there a moment earlier, this one stops here and the
        // password stays as it is. A failure further down rolls the whole method back, so the link is not lost.
        tokenService.consume(token);
        staff.setPasswordHash(encoder.encode(password));
        staff.setStatus(AccountStatus.ACTIVE);
        staff.setFailedAttempts(0);
        staff.setFirstFailedAt(null);
        repository.save(staff);

        tokenService.closeAllOpenLinks(staff.getId());
        auditService.logAs(staff, AuditAction.PASSWORD_SET,
                "Password set using a " + token.getTokenType() + " link");
    }
}


