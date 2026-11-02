package bh.beyonmoney.cardsystem.staff;

import jakarta.persistence.*;

import java.time.LocalDateTime;

/** The customer's optional rating of a finished chat: 1 to 5 stars and a comment. One rating per chat. */
@Entity
@Table(name = "chat_rating")
public class ChatRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "chat_id", nullable = false)
    private Long chatId;

    @Column(name = "stars", nullable = false)
    private int stars;

    @Column(name = "comment", length = 500)
    private String comment;

    @Column(name = "rated_at", insertable = false, updatable = false)
    private LocalDateTime ratedAt;

    protected ChatRating() { }

    public ChatRating(Long chatId, int stars, String comment) {
        this.chatId = chatId;
        this.stars = stars;
        this.comment = comment;
    }

    public Long getId() { return id; }
    public Long getChatId() { return chatId; }
    public int getStars() { return stars; }
    public String getComment() { return comment; }
    public LocalDateTime getRatedAt() { return ratedAt; }
}
