package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import ma.ensa.smartcampus.entity.Utilisateur;

/** Demande de restitution (diagramme : DemandeRestitution), reliée à l'objet réclamé et dotée d'un statut. */
@Entity
@Table(name = "demandes_restitution")
@Getter
@Setter
public class DemandeRestitution {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ObjetPerdu objet;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "demandeur_id")
    private Utilisateur demandeur;
    /** Description privée de l'objet par le demandeur : visible par lui et par les administrateurs. */
    @Column(nullable = false, length = 1000)
    private String preuve;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 12)
    private StatutDemande statut;
    @Column(length = 500)
    private String motif;
    /** Administrateur qui a décidé ou remis l'objet. */
    private String decideur;
    @Column(name = "date_demande", nullable = false)
    private Instant dateDemande;
    @Column(name = "date_decision")
    private Instant dateDecision;
}
