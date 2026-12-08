package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.Setter;

/** Courriel du module LOST, envoyé par la file d'envoi (même principe que MAINT et BOOK). */
@Entity
@Table(name = "objet_mail")
@Getter
@Setter
public class ObjetMail {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ObjetPerdu objet;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ObjetEvent evenement;
    @Column(nullable = false)
    private String destinataire;
    @Column(nullable = false)
    private String corps;
    private Instant prochainEssai;
}
