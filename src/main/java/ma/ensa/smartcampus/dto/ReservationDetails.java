package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;
import ma.ensa.smartcampus.model.StatutReservation;

/** serieId est renseigné pour une réservation récurrente (SC-34), null sinon. */
public record ReservationDetails(long id, long salleId, String salle, String batiment,
        LocalDateTime debut, LocalDateTime fin, StatutReservation statut, String motif, boolean presenceConfirmee,
        Long serieId) {}
