package ma.ensa.smartcampus.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.Reservation;
import ma.ensa.smartcampus.model.StatutReservation;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReservationRepository extends JpaRepository<Reservation, Long> {
    @Query("""
            select r from Reservation r join fetch r.titulaire
            where r.room.id = :roomId and r.statut in :statuts and r.debut < :fin and r.fin > :debut
            order by r.id
            """)
    List<Reservation> withStatus(long roomId, LocalDateTime debut, LocalDateTime fin, Collection<StatutReservation> statuts);

    /** Réservations qui occupent la salle (confirmées ou en attente) sur le créneau. */
    default List<Reservation> conflicting(long roomId, LocalDateTime debut, LocalDateTime fin) {
        return withStatus(roomId, debut, fin, StatutReservation.ACTIFS);
    }

    @EntityGraph(attributePaths = "room")
    List<Reservation> findByTitulaireEmailAndFinAfterOrderByDebut(String email, LocalDateTime now);

    @Query("""
            select count(r) from Reservation r where r.titulaire.id = :userId and r.statut in :statuts
              and r.fin > :now and r.id <> :exclude
            """)
    long countUpcoming(long userId, LocalDateTime now, long exclude, Collection<StatutReservation> statuts);

    @Query("""
            select r from Reservation r where r.titulaire.id = :userId and r.statut in :statuts
              and r.debut < :to and r.fin > :from and r.id <> :exclude
            """)
    List<Reservation> forUserBetween(long userId, LocalDateTime from, LocalDateTime to, long exclude,
            Collection<StatutReservation> statuts);

    @Query("select r.room.id from Reservation r where r.id = :id and r.titulaire.email = :email")
    Optional<Long> ownedRoomId(long id, String email);

    @Query("select r.room.id from Reservation r where r.id = :id")
    Optional<Long> roomIdOf(long id);

    Optional<Reservation> findByIdAndTitulaireEmail(long id, String email);

    @EntityGraph(attributePaths = "room")
    List<Reservation> findBySerieIdOrderByDebut(long serieId);

    /** SC-43 : réservations d'une salle encore actives et pas terminées à partir d'un instant. */
    @Query("""
            select r from Reservation r join fetch r.titulaire join fetch r.room
            where r.room.id = :roomId and r.statut in :statuts and r.fin > :from order by r.debut, r.id
            """)
    List<Reservation> activeFrom(long roomId, LocalDateTime from, Collection<StatutReservation> statuts);

    /** Vue administrateur : réservations à venir, éventuellement filtrées par statut. */
    @EntityGraph(attributePaths = {"room", "titulaire"})
    @Query("""
            select r from Reservation r where r.fin > :now and r.statut in :statuts order by r.debut, r.id
            """)
    List<Reservation> upcomingWithStatus(LocalDateTime now, Collection<StatutReservation> statuts);

    /** Réservations confirmées sans présence après le délai de grâce (règle 4). */
    @Query("""
            select r.id from Reservation r where r.statut = ma.ensa.smartcampus.model.StatutReservation.CONFIRMEE
              and r.presenceLe is null and r.debut < :deadline and r.fin > :now
            """)
    List<Long> noShows(LocalDateTime deadline, LocalDateTime now);

    /** Demandes jamais traitées alors que le créneau a commencé. */
    @Query("""
            select r.id from Reservation r where r.statut = ma.ensa.smartcampus.model.StatutReservation.EN_ATTENTE
              and r.debut <= :now
            """)
    List<Long> expiredRequests(LocalDateTime now);
}
