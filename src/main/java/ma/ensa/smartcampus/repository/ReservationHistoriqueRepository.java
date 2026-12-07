package ma.ensa.smartcampus.repository;

import java.util.List;
import ma.ensa.smartcampus.model.ReservationHistorique;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReservationHistoriqueRepository extends JpaRepository<ReservationHistorique, Long> {
    List<ReservationHistorique> findByReservationIdOrderById(long reservationId);
}
