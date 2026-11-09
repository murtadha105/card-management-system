package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * One PIN attempt reported by the ATM (or the simulator). Only the result is stored,
 * never the PIN itself: the PIN is checked by the bank's card system, not by this system.
 */
@Entity
@Table(name = "pin_attempt")
public class PinAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "card_id", nullable = false)
    private UUID cardId;

    @Column(name = "is_correct", nullable = false)
    private boolean correct;

    @Column(name = "attempted_at", nullable = false)
    private LocalDateTime attemptedAt;

    protected PinAttempt() { }

    public PinAttempt(UUID cardId, boolean correct, LocalDateTime attemptedAt) {
        this.cardId = cardId;
        this.correct = correct;
        this.attemptedAt = attemptedAt;
    }

    public Long getId() { return id; }
    public UUID getCardId() { return cardId; }
    public boolean isCorrect() { return correct; }
    public LocalDateTime getAttemptedAt() { return attemptedAt; }
}
