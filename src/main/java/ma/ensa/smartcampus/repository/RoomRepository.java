package ma.ensa.smartcampus.repository;

import ma.ensa.smartcampus.model.Room;
import java.util.List;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface RoomRepository extends JpaRepository<Room, Long>, JpaSpecificationExecutor<Room> {

    @Override
    @EntityGraph(attributePaths = "equipements")
    List<Room> findAll(Specification<Room> filter, Sort sort);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select r from Room r where r.id = :id")
    java.util.Optional<Room> lockForScheduling(long id);

    @org.springframework.data.jpa.repository.Query("""
            select distinct r.room.id from Reservation r
            where r.statut in (ma.ensa.smartcampus.model.StatutReservation.CONFIRMEE,
                               ma.ensa.smartcampus.model.StatutReservation.EN_ATTENTE)
              and r.room.id in :ids and r.debut < :fin and r.fin > :debut
            """)
    java.util.Set<Long> reservedRooms(List<Long> ids, java.time.LocalDateTime debut, java.time.LocalDateTime fin);

    boolean existsByNomAndBatiment(String nom, String batiment);

    boolean existsByNomAndBatimentAndIdNot(String nom, String batiment, Long id);
}
