package ma.ensa.smartcampus.repository;

import java.util.Optional;
import ma.ensa.smartcampus.model.ReservationSerie;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationSerieRepository extends JpaRepository<ReservationSerie, Long> {
    Optional<ReservationSerie> findByIdAndTitulaireEmail(long id, String email);
}
