package bh.beyonmoney.cardsystem.staff;

import java.util.UUID;

import jakarta.persistence.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;

/** The customer's optional rating of a finished chat: 1 to 5 stars and a comment. One rating per chat. */
@Entity
@Table(name = "chat_rating")
public class ChatRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chat_id", nullable = false)
    private UUID chatId;

    /** The column is TINYINT (1 to 5), so Hibernate must read it as one, even though the field is an int. */
    @JdbcTypeCode(SqlTypes.TINYINT)
    @Column(name = "stars", nullable = false)
    private int stars;

    @Column(name = "comment", length = 500)
    private String comment;

    @Column(name = "rated_at", insertable = false, updatable = false)
    private LocalDateTime ratedAt;

    protected ChatRating() { }

    public ChatRating(UUID chatId, int stars, String comment) {
        this.chatId = chatId;
        this.stars = stars;
        this.comment = comment;
    }

    public Long getId() { return id; }
    public UUID getChatId() { return chatId; }
    public int getStars() { return stars; }
    public String getComment() { return comment; }
    public LocalDateTime getRatedAt() { return ratedAt; }
}
