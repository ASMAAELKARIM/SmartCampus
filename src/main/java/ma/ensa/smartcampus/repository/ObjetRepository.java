package ma.ensa.smartcampus.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.CategorieObjet;
import ma.ensa.smartcampus.model.ObjetPerdu;
import ma.ensa.smartcampus.model.StatutObjet;
import ma.ensa.smartcampus.model.TypeAnnonce;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ObjetRepository extends JpaRepository<ObjetPerdu, Long>, JpaSpecificationExecutor<ObjetPerdu> {

    @Query(value = "select nextval('objet_reference_seq')", nativeQuery = true)
    long nextReferenceNumber();

    /** Verrou sur l'annonce : deux décisions simultanées ne se chevauchent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from ObjetPerdu o where o.id = :id")
    Optional<ObjetPerdu> lockById(long id);

    @EntityGraph(attributePaths = {"room", "auteur"})
    Optional<ObjetPerdu> findWithAuthorById(long id);

    @EntityGraph(attributePaths = {"room"})
    List<ObjetPerdu> findByAuteurEmailOrderByDateDeclarationDesc(String email);

    @EntityGraph(attributePaths = {"room", "auteur"})
    List<ObjetPerdu> findByStatutInOrderByDateDeclarationDesc(Collection<StatutObjet> statuts);

    /** SC-56 : objets trouvés de la même catégorie, trouvés le jour de la perte ou après. */
    @EntityGraph(attributePaths = {"room"})
    List<ObjetPerdu> findByTypeAndCategorieAndStatutInAndDateObjetGreaterThanEqualOrderByDateObjetAsc(
            TypeAnnonce type, CategorieObjet categorie, Collection<StatutObjet> statuts, LocalDate from, Pageable page);

    /** SC-57 : annonces ouvertes publiées avant la limite de conservation. */
    @Query("select o.id from ObjetPerdu o where o.statut = :statut and o.dateDeclaration < :limit order by o.id")
    List<Long> expired(StatutObjet statut, Instant limit);
}
