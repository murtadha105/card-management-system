package bh.beyonmoney.cardsystem.staff;
import jakarta.persistence.*;
import java.time.LocalDateTime;
@Entity
@Table(name= "staff_account")
public class StaffAccount {
@Id
@GeneratedValue(strategy = GenerationType.IDENTITY)
private Long id;
}
