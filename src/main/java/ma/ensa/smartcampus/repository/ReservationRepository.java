package ma.ensa.smartcampus.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.Reservation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    @Query("""
            select r from Reservation r join fetch r.titulaire
            where r.room.id = :roomId and r.annulee = false and r.debut < :fin and r.fin > :debut
            order by r.id
            """)
    List<Reservation> conflicting(long roomId, LocalDateTime debut, LocalDateTime fin);

    @EntityGraph(attributePaths = "room")
    List<Reservation> findByTitulaireEmailAndAnnuleeFalseAndFinAfterOrderByDebut(String email, LocalDateTime now);

    @Query("select r.room.id from Reservation r where r.id = :id and r.titulaire.email = :email")
    Optional<Long> ownedRoomId(long id, String email);

    Optional<Reservation> findByIdAndTitulaireEmail(long id, String email);
}
