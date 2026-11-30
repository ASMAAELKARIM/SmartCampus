package ma.ensa.smartcampus.dto;

import java.time.LocalDateTime;

public record ReservationDetails(long id, long salleId, String salle, String batiment,
        LocalDateTime debut, LocalDateTime fin, boolean annulee) {}
