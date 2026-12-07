package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.Getter;
import lombok.Setter;
import ma.ensa.smartcampus.entity.Utilisateur;

/** Série de réservations hebdomadaires d'un enseignant (SC-34). */
@Entity
@Table(name = "reservation_series")
@Getter
@Setter
public class ReservationSerie {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id")
    private Utilisateur titulaire;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Room room;
    @Column(name = "date_debut", nullable = false)
    private LocalDate dateDebut;
    @Column(name = "date_fin", nullable = false)
    private LocalDate dateFin;
    @Column(name = "heure_debut", nullable = false)
    private LocalTime heureDebut;
    @Column(name = "heure_fin", nullable = false)
    private LocalTime heureFin;
    @Column(name = "intervalle_semaines", nullable = false)
    private int intervalleSemaines;
    @Column(name = "cree_le", nullable = false)
    private Instant creeLe;
}
