package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "reservation_mail")
@Getter
@Setter
public class ReservationMail {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Reservation reservation;
    @Enumerated(EnumType.STRING)
    private ReservationEvent evenement;
    private String destinataire;
    private String corps;
    private Instant prochainEssai;
}
