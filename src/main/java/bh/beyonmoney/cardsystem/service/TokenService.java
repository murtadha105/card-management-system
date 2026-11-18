package bh.beyonmoney.cardsystem.service;

import java.util.UUID;

import bh.beyonmoney.cardsystem.repository.EmailTokenRepository;
import org.springframework.stereotype.Service;
import bh.beyonmoney.cardsystem.staff.EmailToken;
import bh.beyonmoney.cardsystem.staff.TokenType;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

@Service
public class TokenService {

    private final EmailTokenRepository repository;
    private final SettingsService settingsService;
    private final SecureRandom random = new SecureRandom();

    public TokenService(EmailTokenRepository repository, SettingsService settingsService) {
        this.repository = repository;
        this.settingsService = settingsService;
    }

    public int inviteValidityHours() {
        return settingsService.intValue("invite_link_hours", 24);
    }

    public int resetValidityMinutes() {
        return settingsService.intValue("reset_link_minutes", 30);
    }

    private String generateToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public static String hash(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashed = digest.digest(token.getBytes(StandardCharsets.UTF_8));   //replace it with byetes tools use only bytes
            return HexFormat.of().formatHex(hashed);  //64 digit
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
    @Transactional
    public String createToken(UUID staffId, TokenType type, UUID createdBy) {
            String token = generateToken();

        LocalDateTime expiresAt = type == TokenType.INVITE  //is this type will invite or no
                ? LocalDateTime.now().plusHours(inviteValidityHours())
                : LocalDateTime.now().plusMinutes(resetValidityMinutes());

        repository.closeOpenLinks(staffId, type, LocalDateTime.now());
        repository.save(new EmailToken(staffId, type, hash(token), expiresAt, createdBy));

        return token;
    }
    @Transactional(readOnly = true)
    public EmailToken validate(String tokenFromLink) {
        EmailToken token = repository.findByTokenHash(hash(tokenFromLink))
                .orElseThrow(() -> new IllegalArgumentException("This link is not valid."));
        if (
                token.getUsedAt() != null) {
            throw new IllegalArgumentException("This link was already used or replaced by a newer one.");
        }
        if (token.getExpiresAt().isBefore(LocalDateTime.now())) {
            throw new IllegalArgumentException("This link has expired.");
        }
        return token;
    }

    /**
     * Uses the link up. The check and the change are one database statement, so a link cannot be used twice even when
     * two requests arrive at the same moment. The request that loses gets the same answer as a used link.
     */
    @Transactional
    public void consume(EmailToken token) {
        if (repository.claim(token.getId(), LocalDateTime.now()) != 1) {
            throw new IllegalArgumentException("This link was already used or replaced by a newer one.");
        }
    }

    /** After a password was set, no other link of the account stays open. */
    @Transactional
    public void closeAllOpenLinks(UUID staffId) {
        repository.closeAllOpenLinks(staffId, LocalDateTime.now());
    }
}