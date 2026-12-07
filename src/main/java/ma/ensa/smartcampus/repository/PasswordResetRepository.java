package ma.ensa.smartcampus.repository;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import ma.ensa.smartcampus.entity.PasswordReset;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<PasswordReset> findByTokenHash(String hash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PasswordReset p where p.userId = :id")
    Optional<PasswordReset> lockByUserId(long id);

    @Query("select p.userId from PasswordReset p where p.nextMailAttemptAt <= :now order by p.nextMailAttemptAt, p.userId")
    List<Long> dueForMail(Instant now, Pageable page);
}
