package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Historique d'un incident (MaintenanceAction) : acteur, date, statut et note. */
@Entity
@Table(name = "incident_actions")
@Getter
@NoArgsConstructor
public class IncidentAction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private StatutIncident statut;
    @Column(length = 500)
    private String note;
    @Column(nullable = false)
    private String auteur;
    @Column(name = "date_action", nullable = false)
    private Instant dateAction;

    public IncidentAction(Incident incident, String note, String auteur, Instant dateAction) {
        this.incident = incident;
        this.statut = incident.getStatut();
        this.note = note;
        this.auteur = auteur;
        this.dateAction = dateAction;
    }
}
