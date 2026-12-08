package ma.ensa.smartcampus.repository;

import java.util.Collection;
import java.util.List;
import ma.ensa.smartcampus.model.DemandeRestitution;
import ma.ensa.smartcampus.model.StatutDemande;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DemandeRestitutionRepository extends JpaRepository<DemandeRestitution, Long> {

    boolean existsByObjetIdAndDemandeurEmailAndStatutIn(long objetId, String email, Collection<StatutDemande> statuts);

    boolean existsByObjetIdAndStatut(long objetId, StatutDemande statut);

    List<DemandeRestitution> findByObjetIdAndStatutIn(long objetId, Collection<StatutDemande> statuts);

    @EntityGraph(attributePaths = {"objet"})
    List<DemandeRestitution> findByDemandeurEmailOrderByDateDemandeDesc(String email);

    @EntityGraph(attributePaths = {"objet", "objet.room", "objet.auteur", "demandeur"})
    List<DemandeRestitution> findByStatutInOrderByDateDemandeAsc(Collection<StatutDemande> statuts);

    long countByObjetIdAndStatut(long objetId, StatutDemande statut);
}
