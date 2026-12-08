package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;
import ma.ensa.smartcampus.entity.Utilisateur;

/** Incident signalé dans une salle (diagramme de classes : Incident). */
@Entity
@Table(name = "incidents")
@Getter
@Setter
public class Incident {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Référence lisible, ex. INC-2026-0012. */
    @Column(nullable = false, length = 20, unique = true)
    private String reference;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Room room;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "declarant_id")
    private Utilisateur declarant;
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "technicien_id")
    private Utilisateur technicien;
    @Enumerated(EnumType.STRING)
    @Column(name = "type_incident", nullable = false, length = 20)
    private TypeIncident type;
    /** Équipement de la salle concerné, s'il y en a un. */
    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private TypeEquipement equipement;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private PrioriteIncident priorite;
    @Column(nullable = false, length = 1000)
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatutIncident statut;
    /** Raison du statut actuel (rejet, note de résolution). */
    @Column(length = 500)
    private String motif;
    @Column(name = "date_declaration", nullable = false)
    private Instant dateDeclaration;
    @Column(name = "date_en_cours")
    private Instant dateEnCours;
    @Column(name = "date_resolution")
    private Instant dateResolution;
}
