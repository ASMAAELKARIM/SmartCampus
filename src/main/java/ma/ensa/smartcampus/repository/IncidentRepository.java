package ma.ensa.smartcampus.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.Incident;
import ma.ensa.smartcampus.model.StatutIncident;
import ma.ensa.smartcampus.model.TypeEquipement;
import ma.ensa.smartcampus.model.TypeIncident;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface IncidentRepository extends JpaRepository<Incident, Long> {

    @Query(value = "select nextval('incident_reference_seq')", nativeQuery = true)
    long nextReferenceNumber();

    /** Incident encore ouvert décrivant le même problème (anti-doublon). */
    Optional<Incident> findFirstByRoomIdAndTypeAndEquipementAndStatutInOrderById(long roomId, TypeIncident type,
            TypeEquipement equipement, Collection<StatutIncident> statuts);

    Optional<Incident> findFirstByRoomIdAndTypeAndEquipementIsNullAndStatutInOrderById(long roomId, TypeIncident type,
            Collection<StatutIncident> statuts);

    @EntityGraph(attributePaths = {"room", "declarant", "technicien"})
    List<Incident> findByDeclarantEmailOrderByDateDeclarationDesc(String email);

    @EntityGraph(attributePaths = {"room", "declarant", "technicien"})
    Optional<Incident> findWithPeopleById(long id);

    /** Verrou sur l'incident : deux décisions simultanées ne se chevauchent pas. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Incident i where i.id = :id")
    Optional<Incident> lockById(long id);

    @EntityGraph(attributePaths = {"room", "declarant", "technicien"})
    List<Incident> findByStatutIn(Collection<StatutIncident> statuts);

    @EntityGraph(attributePaths = {"room", "declarant", "technicien"})
    List<Incident> findByTechnicienEmail(String email);

    /** SC-52 : incidents ouverts des salles affichées, du plus ancien au plus récent. */
    @EntityGraph(attributePaths = {"room"})
    List<Incident> findByRoomIdInAndStatutInOrderById(Collection<Long> roomIds, Collection<StatutIncident> statuts);
}
