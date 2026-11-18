package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/**
 * The customer's optional answer to "Was your problem solved?" after a finished chat: thumbs up (solved) or thumbs
 * down (not solved), one optional line, and, only after a thumbs down, an optional permission to be contacted.
 * One rating per chat.
 */
@Entity
@Table(name = "chat_rating")
public class ChatRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chat_id", nullable = false)
    private UUID chatId;

    /** True for a thumbs up, false for a thumbs down. */
    @Column(name = "solved", nullable = false)
    private boolean solved;

    @Column(name = "comment", length = 500)
    private String comment;

    /** The customer agreed to be contacted about a problem that was not solved. */
    @Column(name = "contact_ok", nullable = false)
    private boolean contactOk;

    /** When the Operations manager contacted the customer who agreed to it. Empty until then. */
    @Column(name = "contacted_at")
    private LocalDateTime contactedAt;

    @Column(name = "rated_at", insertable = false, updatable = false)
    private LocalDateTime ratedAt;

    protected ChatRating() { }

    public ChatRating(UUID chatId, boolean solved, String comment, boolean contactOk) {
        this.chatId = chatId;
        this.solved = solved;
        this.comment = comment;
        this.contactOk = contactOk && !solved;
    }

    /** Marks the customer as contacted. Only a customer who said not solved and agreed can be marked. */
    public void markContacted(LocalDateTime when) {
        if (solved || !contactOk) {
            throw new IllegalStateException("This customer did not ask to be contacted");
        }
        this.contactedAt = when;
    }

    public Long getId() { return id; }
    public UUID getChatId() { return chatId; }
    public boolean isSolved() { return solved; }
    public String getComment() { return comment; }
    public boolean isContactOk() { return contactOk; }
    public LocalDateTime getContactedAt() { return contactedAt; }
    public LocalDateTime getRatedAt() { return ratedAt; }
}
