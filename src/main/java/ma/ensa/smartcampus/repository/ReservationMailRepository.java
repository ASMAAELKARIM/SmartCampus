package ma.ensa.smartcampus.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.ReservationMail;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface ReservationMailRepository extends JpaRepository<ReservationMail, Long> {
    @Query("""
            select m.id from ReservationMail m where m.prochainEssai <= :now
            and not exists (select prior.id from ReservationMail prior where prior.reservation = m.reservation
                            and prior.id < m.id and prior.prochainEssai is not null)
            order by m.prochainEssai, m.id
            """)
    List<Long> pending(Instant now, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from ReservationMail m where m.id = :id")
    Optional<ReservationMail> lockForDelivery(long id);
}
