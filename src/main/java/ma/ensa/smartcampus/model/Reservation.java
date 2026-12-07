package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.Setter;
import ma.ensa.smartcampus.entity.Utilisateur;

@Entity
@Table(name = "reservations")
@Getter
@Setter
public class Reservation {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Room room;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private Utilisateur titulaire;
    private LocalDateTime debut;
    private LocalDateTime fin;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReservation statut;
    /** Raison du statut actuel (attente, refus, annulation, remplacement, libération). */
    @Column(length = 300)
    private String motif;
    /** Moment où le titulaire a confirmé sa présence. */
    @Column(name = "presence_le")
    private LocalDateTime presenceLe;
    /** Série d'origine pour une réservation récurrente (estRecurrente du diagramme de classes). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "serie_id")
    private ReservationSerie serie;
}
