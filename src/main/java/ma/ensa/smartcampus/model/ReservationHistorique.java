package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Trace d'un changement de statut : qui, quand et pourquoi (RG10). */
@Entity
@Table(name = "reservation_historique")
@Getter
@NoArgsConstructor
public class ReservationHistorique {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Reservation reservation;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReservation statut;
    @Column(length = 300)
    private String motif;
    @Column(nullable = false)
    private String auteur;
    @Column(name = "date_action", nullable = false)
    private Instant dateAction;

    public ReservationHistorique(Reservation reservation, String auteur, Instant dateAction) {
        this.reservation = reservation;
        this.statut = reservation.getStatut();
        this.motif = reservation.getMotif();
        this.auteur = auteur;
        this.dateAction = dateAction;
    }
}
