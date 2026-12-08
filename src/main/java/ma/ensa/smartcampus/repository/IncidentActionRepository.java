package ma.ensa.smartcampus.repository;

import java.util.List;
import ma.ensa.smartcampus.model.IncidentAction;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IncidentActionRepository extends JpaRepository<IncidentAction, Long> {
    List<IncidentAction> findByIncidentIdOrderById(long incidentId);
}
