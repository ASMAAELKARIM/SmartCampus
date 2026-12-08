package ma.ensa.smartcampus.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import ma.ensa.smartcampus.entity.Utilisateur;

/**
 * Annonce d'objet perdu ou trouvé (diagramme : ObjetPerdu), avec les corrections décidées :
 * type PERDU / TROUVE, catégorie, salle facultative complétée d'un lieu libre, détail caché.
 */
@Entity
@Table(name = "objets")
@Getter
@Setter
public class ObjetPerdu {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    /** Référence lisible, ex. OBJ-2026-0007 (utile au bureau de l'administration). */
    @Column(nullable = false, length = 20, unique = true)
    private String reference;
    @Enumerated(EnumType.STRING)
    @Column(name = "type_annonce", nullable = false, length = 10)
    private TypeAnnonce type;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private CategorieObjet categorie;
    @Column(nullable = false, length = 120)
    private String titre;
    @Column(nullable = false, length = 1000)
    private String description;
    /** Précision libre : « Cafétéria », « Parking B »… */
    @Column(nullable = false, length = 120)
    private String lieu;
    /** Salle du campus, facultative : un objet se perd aussi hors des salles. */
    @ManyToOne(fetch = FetchType.LAZY)
    private Room room;
    /** Date de la perte (PERDU) ou de la découverte (TROUVE). */
    @Column(name = "date_objet", nullable = false)
    private LocalDate dateObjet;
    /** Signe distinctif d'un objet trouvé : jamais public, il sert à vérifier les demandes (RG08). */
    @Column(name = "detail_cache", length = 500)
    private String detailCache;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private StatutObjet statut;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "auteur_id")
    private Utilisateur auteur;
    @Column(name = "date_declaration", nullable = false)
    private Instant dateDeclaration;
    @Column(name = "date_cloture")
    private Instant dateCloture;
    /** Type MIME de la photo, null s'il n'y en a pas (la photo elle-même est dans objet_photos). */
    @Column(name = "photo_type", length = 20)
    private String photoType;
}
