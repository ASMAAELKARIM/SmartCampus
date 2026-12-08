package ma.ensa.smartcampus.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.model.IncidentMail;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface IncidentMailRepository extends JpaRepository<IncidentMail, Long> {
    @Query("select m.id from IncidentMail m where m.prochainEssai <= :now order by m.prochainEssai, m.id")
    List<Long> pending(Instant now, Pageable page);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from IncidentMail m where m.id = :id")
    Optional<IncidentMail> lockForDelivery(long id);
}
