package ma.ensa.smartcampus.model;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.LinkedHashSet;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;
import java.util.Set;

/**
 * Salle du campus : identifiant, nom unique par bâtiment, capacité strictement positive et équipements.
 */
@Entity
@Table(name = "rooms")
@Getter
@NoArgsConstructor
public class Room {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Setter
    @NotBlank(message = "Le nom de la salle est obligatoire.")
    @Size(min = 2, max = 100, message = "Le nom de la salle doit contenir entre 2 et 100 caractères.")
    @Column(name = "nom", nullable = false, length = 100)
    private String nom;

    @Setter
    @Column(length = 100)
    private String batiment;

    @Setter
    @Column(name = "accessible_pmr")
    private Boolean accessiblePmr;

    /** Salle sensible (amphithéâtre, laboratoire…) : toute réservation attend un administrateur. */
    @Setter
    @Column(name = "validation_requise", nullable = false)
    private boolean validationRequise;

    @Setter
    @NotNull(message = "La capacité de la salle est obligatoire.")
    @Positive(message = "La capacité de la salle doit être strictement positive.")
    @Column(name = "capacite", nullable = false)
    private Integer capacite;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "room_equipements", joinColumns = @JoinColumn(name = "room_id"))
    @Column(name = "type_equipement", nullable = false, length = 30)
    @Enumerated(EnumType.STRING)
    private Set<TypeEquipement> equipements = new LinkedHashSet<>();

    @CreationTimestamp
    @Column(name = "date_creation", nullable = false, updatable = false)
    private LocalDateTime dateCreation;

    @UpdateTimestamp
    @Column(name = "date_modification")
    private LocalDateTime dateModification;

    public Room(String nom, Integer capacite, Set<TypeEquipement> equipements) {
        this.nom = nom;
        this.capacite = capacite;
        if (equipements != null) {
            this.equipements.addAll(equipements);
            this.equipements.remove(null);
        }
    }
}
