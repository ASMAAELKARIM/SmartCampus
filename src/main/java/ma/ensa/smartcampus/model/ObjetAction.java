package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Historique d'une annonce (RG10) : statut, note, auteur et date de chaque action. */
@Entity
@Table(name = "objet_actions")
@Getter
@NoArgsConstructor
public class ObjetAction {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    private ObjetPerdu objet;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StatutObjet statut;
    @Column(length = 500)
    private String note;
    @Column(nullable = false)
    private String auteur;
    @Column(name = "date_action", nullable = false)
    private Instant dateAction;

    public ObjetAction(ObjetPerdu objet, String note, String auteur, Instant dateAction) {
        this.objet = objet;
        this.statut = objet.getStatut();
        this.note = note;
        this.auteur = auteur;
        this.dateAction = dateAction;
    }
}
