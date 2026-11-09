package bh.beyonmoney.cardsystem.repository;

import java.util.UUID;

import bh.beyonmoney.cardsystem.staff.EmailToken;
import bh.beyonmoney.cardsystem.staff.TokenType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Optional;

public interface EmailTokenRepository extends JpaRepository<EmailToken, Long> {

    Optional<EmailToken> findByTokenHash(String tokenHash);

    boolean existsByStaffIdAndTokenTypeAndUsedAtIsNullAndExpiresAtAfter(UUID staffId, TokenType type,
                                                                        LocalDateTime time);

    /** Closes every link of this kind that was sent earlier and not used yet. */
    @Modifying
    @Query("update EmailToken t set t.usedAt = :now "
            + "where t.staffId = :staffId and t.tokenType = :type and t.usedAt is null")
    int closeOpenLinks(@Param("staffId") UUID staffId,
                       @Param("type") TokenType type,
                       @Param("now") LocalDateTime now);
}