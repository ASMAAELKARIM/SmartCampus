package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Courriel lié à un incident, envoyé par la file d'envoi (même principe que les réservations). */
@Entity
@Table(name = "incident_mail")
@Getter
@Setter
public class IncidentMail {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private Incident incident;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private IncidentEvent evenement;
    @Column(nullable = false)
    private String destinataire;
    @Column(nullable = false)
    private String corps;
    private Instant prochainEssai;
}
