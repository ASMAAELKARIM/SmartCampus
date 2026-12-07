package ma.ensa.smartcampus.dto;

import java.time.Instant;
import ma.ensa.smartcampus.model.StatutReservation;

public record ReservationHistoryEntry(StatutReservation statut, String motif, String auteur, Instant dateAction) {}
