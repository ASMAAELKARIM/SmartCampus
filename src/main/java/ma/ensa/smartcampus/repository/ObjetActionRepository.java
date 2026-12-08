package ma.ensa.smartcampus.repository;

import java.util.List;
import ma.ensa.smartcampus.model.ObjetAction;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ObjetActionRepository extends JpaRepository<ObjetAction, Long> {
    List<ObjetAction> findByObjetIdOrderById(long objetId);

    boolean existsByObjetIdAndAuteurAndNote(long objetId, String auteur, String note);
}
